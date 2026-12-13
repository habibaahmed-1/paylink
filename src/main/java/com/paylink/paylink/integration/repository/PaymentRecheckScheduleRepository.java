package com.paylink.paylink.integration.repository;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.service.PaymentRecheckPolicy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

@Repository
public class PaymentRecheckScheduleRepository {

    private static final Duration CALLBACK_WAIT = Duration.ofMinutes(5);

    private final JdbcTemplate jdbc;
    private final PaymentRecheckPolicy policy = new PaymentRecheckPolicy();

    public PaymentRecheckScheduleRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void scheduleAcceptedTopUp(String paymentReference, Instant acceptedAt) {
        insertSchedule(
                paymentReference,
                "TOPUP_NET",
                acceptedAt,
                null,
                acceptedAt.plus(CALLBACK_WAIT)
        );
    }

    public void scheduleUnknownPayment(
            String paymentReference,
            String billerCode,
            Instant unknownSince
    ) {
        Instant firstCheck = policy.nextRecheckAt(
                PaymentStatus.UNKNOWN, unknownSince, 0
        ).orElseThrow();

        insertSchedule(paymentReference, billerCode, null, unknownSince, firstCheck);
    }

    private void insertSchedule(
            String paymentReference,
            String billerCode,
            Instant acceptedAt,
            Instant unknownSince,
            Instant nextCheckAt
    ) {
        jdbc.update("""
                INSERT INTO payment_recheck_schedule
                    (payment_reference, biller_code, accepted_at, unknown_since,
                     completed_rechecks, next_check_at)
                VALUES (?, ?, ?, ?, 0, ?)
                ON CONFLICT DO NOTHING
                """,
                paymentReference,
                billerCode,
                toUtc(acceptedAt),
                toUtc(unknownSince),
                toUtc(nextCheckAt));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ScheduledPayment> lockNextDue(Instant now) {
        return jdbc.query("""
                SELECT payment_reference, biller_code, accepted_at, unknown_since,
                       completed_rechecks, next_check_at
                FROM payment_recheck_schedule
                WHERE next_check_at <= ?
                ORDER BY next_check_at, payment_reference
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """,
                (rs, rowNumber) -> new ScheduledPayment(
                        rs.getString("payment_reference"),
                        rs.getString("biller_code"),
                        toInstant(rs.getObject("accepted_at", OffsetDateTime.class)),
                        toInstant(rs.getObject("unknown_since", OffsetDateTime.class)),
                        rs.getInt("completed_rechecks"),
                        rs.getObject("next_check_at", OffsetDateTime.class).toInstant()
                ),
                toUtc(now)
        ).stream().findFirst();
    }

    private static OffsetDateTime toUtc(Instant value) {
        return value == null ? null : value.atOffset(ZoneOffset.UTC);
    }

    private static Instant toInstant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public PaymentStatus lockPaymentStatus(String paymentReference) {
        return jdbc.queryForObject("""
            SELECT status
            FROM payments
            WHERE payment_reference = ?
            FOR UPDATE
            """,
                (rs, rowNumber) -> PaymentStatus.valueOf(rs.getString("status")),
                paymentReference);
    }

    public record ScheduledPayment(
            String paymentReference,
            String billerCode,
            Instant acceptedAt,
            Instant unknownSince,
            int completedRechecks,
            Instant nextCheckAt
    ) {
    }
}