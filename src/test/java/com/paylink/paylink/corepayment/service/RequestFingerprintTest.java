package com.paylink.paylink.corepayment.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class RequestFingerprintTest {

    private final UUID serviceId = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private InitiatePaymentCommand command(String amount, Map<String, String> fields) {
        return new InitiatePaymentCommand(
                1L, 1L, "KEY-1", serviceId, "12345678", new BigDecimal(amount), fields);
    }

    @Test
    void sameDetailsGiveTheSameFingerprint() {
        assertEquals(RequestFingerprint.of(command("350.00", Map.of())),
                RequestFingerprint.of(command("350.00", Map.of())));
    }

    @Test
    void theScaleOfTheAmountDoesNotMatter() {
        assertEquals(RequestFingerprint.of(command("350.00", Map.of())),
                RequestFingerprint.of(command("350.0", Map.of())));
    }

    @Test
    void aDifferentAmountGivesADifferentFingerprint() {
        assertNotEquals(RequestFingerprint.of(command("350.00", Map.of())),
                RequestFingerprint.of(command("351.00", Map.of())));
    }

    @Test
    void theOrderOfTheFieldsDoesNotMatter() {
        Map<String, String> first = new LinkedHashMap<>();
        first.put("a", "1");
        first.put("b", "2");
        Map<String, String> second = new LinkedHashMap<>();
        second.put("b", "2");
        second.put("a", "1");

        assertEquals(RequestFingerprint.of(command("350.00", first)),
                RequestFingerprint.of(command("350.00", second)));
    }
}