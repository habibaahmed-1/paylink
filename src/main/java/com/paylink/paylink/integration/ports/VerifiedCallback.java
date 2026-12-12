package com.paylink.paylink.integration.ports;

public record VerifiedCallback(
        String billerCode,
        String paymentReference,
        String externalEventId,
        String payloadHash,
        BillerOutcome outcome
) {
}