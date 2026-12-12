package com.paylink.paylink.integration.service;

import com.paylink.paylink.corepayment.domain.PaymentStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class PaymentRecheckPolicy {

    private static final Duration CALLBACK_WAIT = Duration.ofMinutes(5);

    private static final List<Duration> RECHECK_OFFSETS = List.of(
            Duration.ofMinutes(1),
            Duration.ofMinutes(5),
            Duration.ofMinutes(15)
    );

    public boolean callbackDeadlineReached(
            PaymentStatus status,
            Instant acceptedAt,
            Instant now
    ) {
        if (status != PaymentStatus.SENT_TO_BILLER) {
            return false;
        }

        Objects.requireNonNull(acceptedAt, "acceptedAt is required");
        Objects.requireNonNull(now, "now is required");

        Instant deadline = acceptedAt.plus(CALLBACK_WAIT);
        return !now.isBefore(deadline);
    }

    public Optional<Instant> nextRecheckAt(
            PaymentStatus status,
            Instant unknownSince,
            int completedRechecks
    ) {
        if (completedRechecks < 0) {
            throw new IllegalArgumentException("completedRechecks cannot be negative");
        }

        if (status != PaymentStatus.UNKNOWN || completedRechecks >= RECHECK_OFFSETS.size()) {
            return Optional.empty();
        }

        Objects.requireNonNull(unknownSince, "unknownSince is required");
        Duration offset = RECHECK_OFFSETS.get(completedRechecks);
        return Optional.of(unknownSince.plus(offset));
    }
}