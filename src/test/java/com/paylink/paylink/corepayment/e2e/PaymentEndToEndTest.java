package com.paylink.paylink.corepayment.e2e;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;
import com.paylink.paylink.accountwallet.domain.WalletBalance;
import com.paylink.paylink.accountwallet.service.WalletService;
import com.paylink.paylink.corepayment.api.PaymentController;
import com.paylink.paylink.corepayment.pattern.chain.BlockedAccountCheck;
import com.paylink.paylink.corepayment.pattern.chain.SinglePaymentLimitCheck;
import com.paylink.paylink.corepayment.service.PaymentChecksService;
import com.paylink.paylink.corepayment.service.PaymentQueryService;
import com.paylink.paylink.corepayment.service.PaymentService;
import com.paylink.paylink.corepayment.support.FakeAccountAccessPort;
import com.paylink.paylink.corepayment.support.FakeBillerAdapter;
import com.paylink.paylink.corepayment.support.FakeFeePort;
import com.paylink.paylink.corepayment.support.FakeSystemLimitsPort;
import com.paylink.paylink.corepayment.support.InMemoryLedgerEntryRepository;
import com.paylink.paylink.corepayment.support.InMemoryPaymentRepository;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.repository.JdbcPaymentNotificationRecipients;
import com.paylink.paylink.integration.repository.PaymentRecheckScheduleRepository;
import com.paylink.paylink.integration.service.PaymentNotificationRegistration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentEndToEndTest {

    private final InMemoryLedgerEntryRepository ledger = new InMemoryLedgerEntryRepository();
    private final WalletService wallet = new WalletService(ledger);
    private final FakeBillerAdapter biller = new FakeBillerAdapter();
    private final FakeAccountAccessPort access = new FakeAccountAccessPort();
    private final InMemoryPaymentRepository repository = new InMemoryPaymentRepository();
    private final PaymentRecheckScheduleRepository schedules = mock(PaymentRecheckScheduleRepository.class);
    private final AtomicInteger counter = new AtomicInteger(1000);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ledger.append(new LedgerEntry(1L, new BigDecimal("1000.00"), new BigDecimal("0.00"), "CREDIT", "SEED-1"));

        when(schedules.lockPaymentStatus(anyString())).thenAnswer(invocation ->
                repository.findByPaymentReference(invocation.getArgument(0)).orElseThrow().getStatus());

        PaymentNotificationRegistration notifications = new PaymentNotificationRegistration(
                repository,
                mock(JdbcPaymentNotificationRecipients.class),
                mock(ApplicationEventPublisher.class));

        PaymentService service = new PaymentService(
                new FakeFeePort(),
                wallet,
                repository,
                new PaymentChecksService(List.of(
                        new BlockedAccountCheck(access),
                        new SinglePaymentLimitCheck(new FakeSystemLimitsPort()))),
                id -> biller,
                () -> "PAY-" + counter.incrementAndGet(),
                schedules,
                TransactionOperations.withoutTransaction(),
                notifications);

        mvc = MockMvcBuilders
                .standaloneSetup(new PaymentController(service, new PaymentQueryService(repository)))
                .build();
    }

    private ResultActions pay(String amount, String key) throws Exception {
        String body = """
                {"walletId":1,
                 "serviceId":"11111111-1111-1111-1111-111111111101",
                 "billerAccountRef":"METER-123",
                 "amount":%s,
                 "fields":{"meterNumber":"METER-123"}}""".formatted(amount);
        return mvc.perform(post("/api/payments")
                .header("X-Customer-Id", "1")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private void assertBalance(String available, String held) {
        WalletBalance balance = wallet.getBalance(1L);
        assertEquals(0, new BigDecimal(available).compareTo(balance.availableBalance()),
                "available was " + balance.availableBalance());
        assertEquals(0, new BigDecimal(held).compareTo(balance.heldBalance()),
                "held was " + balance.heldBalance());
    }

    private static BillerOutcome outcome(BillerOutcome.Kind kind) {
        return new BillerOutcome(kind, null, null, null);
    }

    @Test
    void theFullPaymentPathFromThePlan() throws Exception {
        biller.nextOutcome = outcome(BillerOutcome.Kind.CONFIRMED);
        AtomicReference<WalletBalance> whileWithBiller = new AtomicReference<>();
        biller.onSubmit = () -> whileWithBiller.set(wallet.getBalance(1L));

        pay("350.00", "key-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.paymentReference").value("PAY-1001"));

        assertEquals(0, new BigDecimal("647.50").compareTo(whileWithBiller.get().availableBalance()));
        assertEquals(0, new BigDecimal("352.50").compareTo(whileWithBiller.get().heldBalance()));
        assertEquals(0, new BigDecimal("350.00").compareTo(biller.lastRequest.billAmount()));
        assertEquals(1, biller.submitCalls);
        assertBalance("647.50", "0.00");

        mvc.perform(get("/api/payments/PAY-1001").header("X-Customer-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void sendingTheSameRequestTwiceChargesOnce() throws Exception {
        biller.nextOutcome = outcome(BillerOutcome.Kind.CONFIRMED);

        pay("350.00", "key-1").andExpect(status().isOk());
        int entriesAfterFirst = ledger.size();
        pay("350.00", "key-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentReference").value("PAY-1001"));

        assertEquals(entriesAfterFirst, ledger.size());
        assertEquals(1, biller.submitCalls);
        assertBalance("647.50", "0.00");
    }

    @Test
    void theSameKeyWithAnotherAmountIsAConflict() throws Exception {
        biller.nextOutcome = outcome(BillerOutcome.Kind.CONFIRMED);

        pay("350.00", "key-1").andExpect(status().isOk());
        pay("360.00", "key-1")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_CONFLICT"));

        assertEquals(1, biller.submitCalls);
        assertBalance("647.50", "0.00");
    }

    @Test
    void aTimeoutKeepsTheFundsHeld() throws Exception {
        biller.nextOutcome = outcome(BillerOutcome.Kind.TIMEOUT);

        pay("350.00", "key-1")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.code").value("BILLER_TIMEOUT"))
                .andExpect(jsonPath("$.status").value("UNKNOWN"));

        assertBalance("647.50", "352.50");
    }

    @Test
    void notEnoughMoneyIsRejectedAndNothingIsHeld() throws Exception {
        pay("2000.00", "key-1")
                            .andExpect(status().isUnprocessableEntity())
                            .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));

        assertBalance("1000.00", "0.00");
        assertEquals(0, biller.submitCalls);
    }
    
    @Test
    void anAmountAboveTheSingleLimitIsRejectedBeforeTouchingTheWallet() throws Exception {
        pay("10000.01", "key-2")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("LIMIT_EXCEEDED"));

        assertBalance("1000.00", "0.00");
        assertEquals(0, biller.submitCalls);
    }

    @Test
    void aBlockedAccountIsStoppedBeforeAnyMoneyMoves() throws Exception {
        access.restricted = true;

        pay("350.00", "key-1")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_BLOCKED"));

        assertBalance("1000.00", "0.00");
        assertEquals(0, biller.submitCalls);
    }

    @Test
    @Disabled("Enable when WalletService.releaseHeldFunds is implemented")
    void aRefusalReleasesTheHoldAndRefunds() throws Exception {
        biller.nextOutcome = new BillerOutcome(BillerOutcome.Kind.REFUSED, null,
                "OVERPAYMENT", "Payment amount exceeds the bill amount.");

        pay("350.00", "key-1")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value("REFUNDED"));

        assertBalance("1000.00", "0.00");
    }
}