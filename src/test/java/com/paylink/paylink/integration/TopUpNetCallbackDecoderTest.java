package com.paylink.paylink.integration;

import com.paylink.paylink.integration.pattern.adapter.TopUpNetCallbackDecoder;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.ports.CallbackEnvelope;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TopUpNetCallbackDecoderTest {

    @Test
    void decodesSuccessAndPreservesEventAndPaymentReferences() {
        String body = """
                {
                  "eventId": "TN-EVT-001",
                  "paymentReference": "PAY-3001",
                  "status": "success"
                }
                """;

        var envelope = new CallbackEnvelope(
                body, Map.of("Content-Type", "application/json")
        );

        var callback = new TopUpNetCallbackDecoder().decodeCallback(envelope);

        assertEquals("TN-EVT-001", callback.externalEventId());
        assertEquals("PAY-3001", callback.paymentReference());
        assertEquals(BillerOutcome.Kind.CONFIRMED, callback.outcome().kind());
    }

    @Test
    void decodesFailedCallbackAndPreservesReason() {
        String body = """
                {
                  "eventId": "TN-EVT-002",
                  "paymentReference": "PAY-3002",
                  "status": "failed",
                  "reasonCode": "TOPUP_DECLINED",
                  "reasonMessage": "The mobile top-up was declined."
                }
                """;

        var envelope = new CallbackEnvelope(
                body, Map.of("Content-Type", "application/json")
        );

        var callback = new TopUpNetCallbackDecoder().decodeCallback(envelope);

        assertEquals("TN-EVT-002", callback.externalEventId());
        assertEquals("PAY-3002", callback.paymentReference());
        assertEquals(BillerOutcome.Kind.REFUSED, callback.outcome().kind());
        assertEquals("TOPUP_DECLINED", callback.outcome().reasonCode());
        assertEquals("The mobile top-up was declined.", callback.outcome().reasonMessage());
    }
}