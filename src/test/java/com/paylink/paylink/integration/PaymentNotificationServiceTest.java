package com.paylink.paylink.integration;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.service.PaymentNotificationService;
import com.paylink.paylink.integration.service.PaymentNotificationService.Gateway;
import com.paylink.paylink.integration.service.PaymentNotificationService.Recipient;
import org.junit.jupiter.api.Test;

import static com.paylink.paylink.integration.service.PaymentNotificationService.Channel.PUSH;
import static com.paylink.paylink.integration.service.PaymentNotificationService.Channel.SMS;
import static com.paylink.paylink.integration.service.PaymentNotificationService.Delivery.DELIVERED;
import static com.paylink.paylink.integration.service.PaymentNotificationService.Delivery.FAILED;
import static com.paylink.paylink.integration.service.PaymentNotificationService.Delivery.SKIPPED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class PaymentNotificationServiceTest {

    private static final String REF = "PAY-3001";
    private static final String MOBILE = "01000000001";
    private static final String TOKEN = "test-push-token";
    private static final String SUCCESS = "Payment PAY-3001 completed successfully.";

    private final Gateway gateway = mock(Gateway.class);
    private final PaymentNotificationService service = new PaymentNotificationService(gateway);
    private final Recipient customer = new Recipient(MOBILE, TOKEN, false);

    @Test
    void sendsCompletionToBothCustomerChannels() {
        when(gateway.send(SMS, MOBILE, SUCCESS)).thenReturn(true);
        when(gateway.send(PUSH, TOKEN, SUCCESS)).thenReturn(true);

        var result = service.notifyCustomer(REF, PaymentStatus.COMPLETED, null, customer);

        assertEquals(DELIVERED, result.sms());
        assertEquals(DELIVERED, result.push());
        verify(gateway).send(SMS, MOBILE, SUCCESS);
        verify(gateway).send(PUSH, TOKEN, SUCCESS);
    }

    @Test
    void includesTheAquaCoOverpaymentReasonInFailureMessages() {
        String reason = "Payment amount exceeds the bill amount.";
        String message = "Payment PAY-3001 failed. " + reason;

        service.notifyCustomer(REF, PaymentStatus.FAILED, reason, customer);

        verify(gateway).send(SMS, MOBILE, message);
        verify(gateway).send(PUSH, TOKEN, message);
    }

    @Test
    void translatesStoredOverpaymentCodeForSmsAndPush() {
        String message = "Payment PAY-3001 failed. Payment amount exceeds the bill amount.";

        service.notifyCustomer(REF, PaymentStatus.FAILED, "OVERPAYMENT", customer);

        verify(gateway).send(SMS, MOBILE, message);
        verify(gateway).send(PUSH, TOKEN, message);
        verifyNoMoreInteractions(gateway);
    }

    @Test
    void stillSendsPushWhenSmsProviderThrows() {
        when(gateway.send(SMS, MOBILE, SUCCESS))
                .thenThrow(new IllegalStateException("SMS provider unavailable"));
        when(gateway.send(PUSH, TOKEN, SUCCESS)).thenReturn(true);

        var result = service.notifyCustomer(REF, PaymentStatus.COMPLETED, null, customer);

        assertEquals(FAILED, result.sms());
        assertEquals(DELIVERED, result.push());
    }

    @Test
    void keepsSuccessfulSmsWhenPushFails() {
        when(gateway.send(SMS, MOBILE, SUCCESS)).thenReturn(true);
        when(gateway.send(PUSH, TOKEN, SUCCESS)).thenReturn(false);

        var result = service.notifyCustomer(REF, PaymentStatus.COMPLETED, null, customer);

        assertEquals(DELIVERED, result.sms());
        assertEquals(FAILED, result.push());
    }

    @Test
    void sendsOnlyAProcessingMessageForUnknownPayment() {
        String message = "Payment PAY-3001 is still processing.";

        service.notifyCustomer(REF, PaymentStatus.UNKNOWN, null, customer);

        verify(gateway).send(SMS, MOBILE, message);
        verify(gateway).send(PUSH, TOKEN, message);
        verifyNoMoreInteractions(gateway);
    }

    @Test
    void sendsGuestSmsAndSkipsPush() {
        var guest = new Recipient(MOBILE, null, true);
        when(gateway.send(SMS, MOBILE, SUCCESS)).thenReturn(true);

        var result = service.notifyCustomer(REF, PaymentStatus.COMPLETED, null, guest);

        assertEquals(DELIVERED, result.sms());
        assertEquals(SKIPPED, result.push());
        verify(gateway).send(SMS, MOBILE, SUCCESS);
        verifyNoMoreInteractions(gateway);
    }
}