package com.paylink.paylink.integration.service;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.paylink.shared.eventbus.RabbitMqConfig;
import com.paylink.paylink.shared.eventbus.RabbitMqEventBus;
import com.paylink.paylink.shared.events.RabbitPaymentEvent;

@Component
@ConditionalOnProperty(
        name = "paylink.eventbus.rabbit.enabled",
        havingValue = "true"
)
public class RabbitReconciliationConsumer {

    private final RabbitMqEventBus eventBus;
    private final JdbcTemplate jdbc;

    public RabbitReconciliationConsumer(
            RabbitMqEventBus eventBus,
            JdbcTemplate jdbc
    ) {
        this.eventBus = eventBus;
        this.jdbc = jdbc;
    }

    @Transactional
    @RabbitListener(
            queues = RabbitMqConfig.RECONCILIATION_QUEUE
    )
    public void receivePaymentOutcome(Message message) {

        RabbitPaymentEvent event = eventBus.decode(message);

        jdbc.update("""
                INSERT INTO reconciliation_events (
                    event_id,
                    payment_reference,
                    payment_status,
                    failure_reason
                )
                VALUES (?, ?, ?, ?)
                ON CONFLICT (event_id) DO NOTHING
                """,
                event.eventId(),
                event.paymentReference(),
                event.status().name(),
                event.failureReason()
        );
    }
}