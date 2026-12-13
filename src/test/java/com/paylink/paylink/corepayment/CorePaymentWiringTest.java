package com.paylink.paylink.corepayment;

import com.paylink.paylink.corepayment.api.PaymentController;
import com.paylink.paylink.corepayment.service.PaymentQueryService;
import com.paylink.paylink.corepayment.service.PaymentResolutionService;
import com.paylink.paylink.corepayment.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class CorePaymentWiringTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentQueryService queryService;

    @Autowired
    private PaymentResolutionService resolutionService;

    @Autowired
    private PaymentController controller;

    @Test
    void theCorePaymentBeansAreWired() {
        assertNotNull(paymentService);
        assertNotNull(queryService);
        assertNotNull(resolutionService);
        assertNotNull(controller);
    }
}