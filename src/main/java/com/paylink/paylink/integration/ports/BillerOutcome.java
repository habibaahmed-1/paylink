package com.paylink.paylink.integration.ports;

public record BillerOutcome(
        Kind kind,
        String externalReference,
        String reasonCode,
        String reasonMessage
) {
    public enum Kind {
        CONFIRMED,
        REFUSED,
        PENDING,
        TIMEOUT,
        TRANSPORT_ERROR
    }
}