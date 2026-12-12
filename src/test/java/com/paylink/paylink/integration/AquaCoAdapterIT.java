package com.paylink.paylink.integration;

import com.paylink.paylink.integration.pattern.adapter.AquaCoAdapter;
import com.paylink.paylink.integration.ports.BillerInquiry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.BillerPayment;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AquaCoAdapterIT {

    @Test
    void returnsWaterBillForRequestedSubscriber() {
        var adapter = new AquaCoAdapter("http://localhost:8082");
        var inquiry = new BillerInquiry(
                UUID.randomUUID(),
                Map.of("subscriberNumber", "W-1001")
        );

        var bill = adapter.inquire(inquiry);

        assertEquals("W-1001", bill.billerAccountRef());
        assertEquals(new BigDecimal("100.00"), bill.billAmount());
    }

    @Test
    void confirmsWaterPaymentAndReturnsProviderReference() {
        var adapter = new AquaCoAdapter("http://localhost:8082");
        var payment = new BillerPayment(
                "PAY-AQUA-" + UUID.randomUUID(),
                "W-1001",
                new BigDecimal("100.00"),
                Map.of()
        );

        var outcome = adapter.submitPayment(payment);

        assertEquals(BillerOutcome.Kind.CONFIRMED, outcome.kind());
        org.junit.jupiter.api.Assertions.assertNotNull(outcome.externalReference());
        org.junit.jupiter.api.Assertions.assertTrue(outcome.externalReference().startsWith("AQ-"));
    }

    @Test
    void refusesOverpaymentAndPreservesReason() {
        var adapter = new AquaCoAdapter("http://localhost:8082");
        var payment = new BillerPayment(
                "PAY-AQUA-OVER-" + UUID.randomUUID(),
                "W-1001",
                new BigDecimal("100.01"),
                Map.of()
        );

        var outcome = adapter.submitPayment(payment);

        assertEquals(BillerOutcome.Kind.REFUSED, outcome.kind());
        assertEquals("OVERPAYMENT", outcome.reasonCode());
        assertEquals("Payment amount exceeds the bill amount.", outcome.reasonMessage());
    }

    @Test
    void findsConfirmedPaymentByOriginalReference() {
        var adapter = new AquaCoAdapter("http://localhost:8082");
        String reference = "PAY-AQUA-STATUS-" + UUID.randomUUID();
        var payment = new BillerPayment(
                reference,
                "W-1001",
                new BigDecimal("100.00"),
                Map.of()
        );

        var submitted = adapter.submitPayment(payment);
        assertEquals(BillerOutcome.Kind.CONFIRMED, submitted.kind());
        org.junit.jupiter.api.Assertions.assertNotNull(submitted.externalReference());

        var checked = adapter.queryStatus(reference);
        assertEquals(BillerOutcome.Kind.CONFIRMED, checked.kind());
        assertEquals(submitted.externalReference(), checked.externalReference());
    }
}