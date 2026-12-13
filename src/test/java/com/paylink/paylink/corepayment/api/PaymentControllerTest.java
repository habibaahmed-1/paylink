package com.paylink.paylink.corepayment.api;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.domain.ServiceDisabledException;
import com.paylink.paylink.corepayment.service.InitiatePaymentCommand;
import com.paylink.paylink.corepayment.service.InitiatePaymentResult;
import com.paylink.paylink.corepayment.service.PaymentQueryService;
import com.paylink.paylink.corepayment.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentControllerTest {

    private static final String BODY = """
            {"walletId":1,
             "serviceId":"11111111-1111-1111-1111-111111111101",
             "billerAccountRef":"METER-123",
             "amount":350.00,
             "fields":{"meterNumber":"METER-123"}}""";

    private final PaymentService paymentService = mock(PaymentService.class);
    private final PaymentQueryService queryService = mock(PaymentQueryService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new PaymentController(paymentService, queryService))
            .build();

    private static Payment payment(long customerId, PaymentStatus... path) {
        Payment payment = new Payment("PAY-1", 1L, customerId,
                new BigDecimal("350.00"), new BigDecimal("2.50"));
        for (PaymentStatus next : path) {
            payment.moveTo(next);
        }
        return payment;
    }

    private static Payment completed(long customerId) {
        return payment(customerId, PaymentStatus.FUNDS_HELD,
                PaymentStatus.SENT_TO_BILLER, PaymentStatus.COMPLETED);
    }

    private org.springframework.test.web.servlet.ResultActions pay(String customerId, String key) throws Exception {
        var request = post("/api/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY);
        if (customerId != null) {
            request.header("X-Customer-Id", customerId);
        }
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mvc.perform(request);
    }

    @Test
    void acceptedPaymentReturns200AndPassesTheCommandToTheService() throws Exception {
        when(paymentService.initiatePayment(any())).thenReturn(InitiatePaymentResult.accepted(completed(7L)));

        pay("7", "key-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.paymentReference").value("PAY-1"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        ArgumentCaptor<InitiatePaymentCommand> captor = ArgumentCaptor.forClass(InitiatePaymentCommand.class);
        verify(paymentService).initiatePayment(captor.capture());
        assertEquals(7L, captor.getValue().customerId());
        assertEquals(1L, captor.getValue().walletId());
        assertEquals("key-1", captor.getValue().idempotencyKey());
        assertEquals("METER-123", captor.getValue().billerAccountRef());
    }

    @Test
    void rejectedPaymentReturns422WithTheReasonCode() throws Exception {
        when(paymentService.initiatePayment(any())).thenReturn(
                InitiatePaymentResult.rejected(payment(7L, PaymentStatus.REJECTED), "INSUFFICIENT_FUNDS"));

        pay("7", "key-1")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));
    }

    @Test
    void blockedAccountReturns403() throws Exception {
        when(paymentService.initiatePayment(any())).thenReturn(
                InitiatePaymentResult.rejected(payment(7L, PaymentStatus.REJECTED), "ACCOUNT_BLOCKED"));

        pay("7", "key-1")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_BLOCKED"));
    }

    @Test
    void sameKeyWithDifferentDetailsReturns409() throws Exception {
        when(paymentService.initiatePayment(any())).thenReturn(
                InitiatePaymentResult.rejected(completed(7L), "DUPLICATE_CONFLICT"));

        pay("7", "key-1")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_CONFLICT"));
    }

    @Test
    void unknownOutcomeReturns202AndSaysTheFundsStayHeld() throws Exception {
        when(paymentService.initiatePayment(any())).thenReturn(InitiatePaymentResult.accepted(
                payment(7L, PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, PaymentStatus.UNKNOWN)));

        pay("7", "key-1")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BILLER_TIMEOUT"))
                .andExpect(jsonPath("$.status").value("UNKNOWN"));
    }

    @Test
    void refundedPaymentReturns422WithBillerRejected() throws Exception {
        when(paymentService.initiatePayment(any())).thenReturn(InitiatePaymentResult.accepted(
                payment(7L, PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER,
                        PaymentStatus.FAILED, PaymentStatus.REFUNDED)));

        pay("7", "key-1")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BILLER_REJECTED"))
                .andExpect(jsonPath("$.status").value("REFUNDED"));
    }

    @Test
    void missingCustomerReturns401() throws Exception {
        pay(null, "key-1")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void missingIdempotencyKeyReturns400() throws Exception {
        pay("7", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_IDEMPOTENCY_KEY"));
    }

    @Test
    void invalidAmountReturns400() throws Exception {
        when(paymentService.initiatePayment(any()))
                .thenThrow(new IllegalArgumentException("amount must be positive"));

        pay("7", "key-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_AMOUNT"));
    }

    @Test
    void disabledServiceReturns422() throws Exception {
        when(paymentService.initiatePayment(any()))
                .thenThrow(new ServiceDisabledException("Unknown or inactive service"));

        pay("7", "key-1")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("SERVICE_DISABLED"));
    }

    @Test
    void ownerCanReadHisPayment() throws Exception {
        when(queryService.getPaymentStatus("PAY-1")).thenReturn(Optional.of(completed(7L)));

        mvc.perform(get("/api/payments/PAY-1").header("X-Customer-Id", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentReference").value("PAY-1"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void anotherCustomerGetsPaymentNotFound() throws Exception {
        when(queryService.getPaymentStatus("PAY-1")).thenReturn(Optional.of(completed(7L)));

        mvc.perform(get("/api/payments/PAY-1").header("X-Customer-Id", "8"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"));
    }

    @Test
    void unknownReferenceGetsPaymentNotFound() throws Exception {
        when(queryService.getPaymentStatus("PAY-9")).thenReturn(Optional.empty());

        mvc.perform(get("/api/payments/PAY-9").header("X-Customer-Id", "7"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"));
    }

    @Test
    void historyShowsOnlyThePaymentsOfTheCaller() throws Exception {
        when(queryService.getPaymentHistory(1L)).thenReturn(List.of(completed(7L), completed(9L)));

        mvc.perform(get("/api/wallets/1/payments").header("X-Customer-Id", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.payments.length()").value(1));
    }
}