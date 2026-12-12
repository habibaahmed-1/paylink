package com.paylink.paylink.integration;

import com.paylink.paylink.integration.pattern.adapter.AquaCoAdapter;
import com.paylink.paylink.integration.ports.BillerInquiry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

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
}