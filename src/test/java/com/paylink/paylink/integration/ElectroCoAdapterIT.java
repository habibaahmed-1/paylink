package com.paylink.paylink.integration;

import com.paylink.paylink.integration.pattern.adapter.ElectroCoAdapter;
import com.paylink.paylink.integration.ports.BillerInquiry;
import com.paylink.paylink.integration.ports.BillerPayment;
import org.junit.jupiter.api.Test;

import com.paylink.paylink.integration.ports.BillerOutcome;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ElectroCoAdapterIT {

    @Test
    void returnsElectricityBillForRequestedMeter() {
        var adapter = new ElectroCoAdapter("http://localhost:8081");
        var inquiry = new BillerInquiry(
                UUID.fromString("11111111-1111-1111-1111-111111111101"),
                Map.of("meterNumber", "12345678")
        );

        var bill = adapter.inquire(inquiry);

        assertEquals("12345678", bill.billerAccountRef());
        assertEquals(new BigDecimal("350.00"), bill.billAmount());
    }

    @Test
    void confirmsPaymentAndReturnsSameExternalReferenceOnStatusQuery() {
        var adapter = new ElectroCoAdapter("http://localhost:8081");
        String reference = "PAY-IT-" + UUID.randomUUID();

        var payment = new BillerPayment(
                reference,
                "12345678",
                new BigDecimal("350.00"),
                Map.of()
        );

        var submitted = adapter.submitPayment(payment);
        var checked = adapter.queryStatus(reference);

        assertEquals(BillerOutcome.Kind.CONFIRMED, submitted.kind());
        assertNotNull(submitted.externalReference());
        assertEquals(BillerOutcome.Kind.CONFIRMED, checked.kind());
        assertEquals(submitted.externalReference(), checked.externalReference());
    }

    @Test
    void timesOutThenFindsTheOriginalPayment() {
        var adapter = new ElectroCoAdapter("http://localhost:8081");
        String reference = "PAY-TIMEOUT-" + UUID.randomUUID();

        var payment = new BillerPayment(
                reference,
                "12345678",
                new BigDecimal("350.00"),
                Map.of()
        );

        var submitted = adapter.submitPayment(payment);
        assertEquals(BillerOutcome.Kind.TIMEOUT, submitted.kind());

        var checked = adapter.queryStatus(reference);
        assertEquals(BillerOutcome.Kind.CONFIRMED, checked.kind());
        assertNotNull(checked.externalReference());
    }
}