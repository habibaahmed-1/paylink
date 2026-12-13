package com.paylink.paylink.corepayment;

import com.paylink.paylink.corepayment.service.PaymentService;
import com.paylink.paylink.corepayment.service.PaymentTimeoutService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class CorePaymentWiringTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentTimeoutService timeoutService;

    @Test
    void theCorePaymentBeansAreWired() {
        assertNotNull(paymentService);
        assertNotNull(timeoutService);
    }
}