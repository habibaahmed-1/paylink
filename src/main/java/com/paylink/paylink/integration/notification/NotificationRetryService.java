package com.paylink.paylink.integration.notification;

import com.paylink.paylink.integration.notification.NotificationTransport.Channel;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

public final class NotificationRetryService {

    // One initial attempt plus up to three retries.
    private static final int MAX_ATTEMPTS = 4;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final NotificationTransport transport;
    private final Clock clock;
    private final Duration retryDelay;

    public NotificationRetryService(
            JdbcTemplate jdbc,
            PlatformTransactionManager manager,
            NotificationTransport transport,
            Clock clock,
            Duration retryDelay
    ) {
        if (retryDelay.toMillis() < 1) {
            throw new IllegalArgumentException("retryDelay must be at least one millisecond");
        }

        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(manager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transport = transport;
        this.clock = clock;
        this.retryDelay = retryDelay;
    }

    public boolean sendNew(Channel channel, String destination, String message) {
        UUID deliveryId = UUID.randomUUID();

        if (channel == Channel.PUSH) {
            return sendOnce(deliveryId, channel, destination, message);
        }

        tx.executeWithoutResult(transaction -> jdbc.update("""
                INSERT INTO notification_delivery
                    (delivery_id, channel, destination, message_body,
                     attempt_count, delivery_status, next_attempt_ms)
                VALUES (?, ?, ?, ?, 0, 'PENDING', ?)
                """,
                deliveryId, channel.name(), destination, message, clock.millis()
        ));

        return attempt(deliveryId);
    }

    public void processDue() {
        var deliveryIds = jdbc.query("""
                SELECT delivery_id
                FROM notification_delivery
                WHERE delivery_status = 'PENDING'
                  AND next_attempt_ms <= ?
                ORDER BY next_attempt_ms, delivery_id
                LIMIT 100
                """,
                (rs, rowNum) -> rs.getObject("delivery_id", UUID.class),
                clock.millis()
        );

        for (UUID deliveryId : deliveryIds) {
            attempt(deliveryId);
        }
    }

    private boolean attempt(UUID deliveryId) {
        return Boolean.TRUE.equals(tx.execute(transaction -> {
            var delivery = Objects.requireNonNull(jdbc.queryForObject("""
                    SELECT channel, destination, message_body, attempt_count,
                           delivery_status, next_attempt_ms
                    FROM notification_delivery
                    WHERE delivery_id = ?
                    FOR UPDATE
                    """,
                    (rs, rowNum) -> new Delivery(
                            Channel.valueOf(rs.getString("channel")),
                            rs.getString("destination"),
                            rs.getString("message_body"),
                            rs.getInt("attempt_count"),
                            rs.getString("delivery_status"),
                            rs.getObject("next_attempt_ms", Long.class)
                    ),
                    deliveryId
            ));

            if (!delivery.status().equals("PENDING")) {
                return delivery.status().equals("DELIVERED");
            }

            if (delivery.nextAttemptMs() > clock.millis()) {
                return false;
            }

            boolean delivered = sendOnce(
                    deliveryId,
                    delivery.channel(),
                    delivery.destination(),
                    delivery.message()
            );

            int attempts = delivery.attemptCount() + 1;
            String status;
            Long nextAttemptMs = null;

            if (delivered) {
                status = "DELIVERED";
            } else if (attempts >= MAX_ATTEMPTS) {
                status = "UNDELIVERED";
            } else {
                status = "PENDING";
                nextAttemptMs = clock.instant().plus(retryDelay).toEpochMilli();
            }

            jdbc.update("""
                    UPDATE notification_delivery
                    SET attempt_count = ?, delivery_status = ?, next_attempt_ms = ?
                    WHERE delivery_id = ?
                    """,
                    attempts, status, nextAttemptMs, deliveryId
            );

            return delivered;
        }));
    }

    private boolean sendOnce(
            UUID deliveryId,
            Channel channel,
            String destination,
            String message
    ) {
        try {
            return transport.send(deliveryId, channel, destination, message);
        } catch (RuntimeException providerUnavailable) {
            return false;
        }
    }

    private record Delivery(
            Channel channel,
            String destination,
            String message,
            int attemptCount,
            String status,
            Long nextAttemptMs
    ) {}
}