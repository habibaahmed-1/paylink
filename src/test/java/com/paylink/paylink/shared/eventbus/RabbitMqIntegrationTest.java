package com.paylink.paylink.shared.eventbus;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.shared.events.RabbitPaymentEvent;

@EnabledIfEnvironmentVariable(
        named = "RABBITMQ_PASSWORD",
        matches = ".+"
)
class RabbitMqIntegrationTest {

    @Test
    void shouldDeliverEventToBothQueues() {

        CachingConnectionFactory connection =
                new CachingConnectionFactory("localhost", 5672);

        connection.setUsername("paylink");
        connection.setPassword(
                System.getenv("RABBITMQ_PASSWORD")
        );

        RabbitAdmin admin = new RabbitAdmin(connection);

        String suffix = UUID.randomUUID().toString();

        Queue notifications = new Queue(
                "test.notifications." + suffix,
                true, false, true
        );

        Queue reconciliation = new Queue(
                "test.reconciliation." + suffix,
                true, false, true
        );

        try {
            String exchangeName = "test.events." + suffix;
            TopicExchange exchange = new TopicExchange(
                    RabbitMqConfig.EXCHANGE,
                    true,
                    false
            );

            admin.declareExchange(exchange);
            admin.declareQueue(notifications);
            admin.declareQueue(reconciliation);

            admin.declareBinding(
                    BindingBuilder.bind(notifications)
                            .to(exchange)
                            .with("payment.#")
            );

            admin.declareBinding(
                    BindingBuilder.bind(reconciliation)
                            .to(exchange)
                            .with("payment.#")
            );

            RabbitTemplate template =
                    new RabbitTemplate(connection);

            RabbitMqEventBus bus =
                    new RabbitMqEventBus(template);

            RabbitPaymentEvent event = new RabbitPaymentEvent(
                    UUID.randomUUID().toString(),
                    "TEST-PAY-001",
                    PaymentStatus.COMPLETED,
                    null
            );

            bus.publish(event);

            Message first = template.receive(
                    notifications.getName(), 5000
            );

            Message second = template.receive(
                    reconciliation.getName(), 5000
            );

            assertNotNull(first);
            assertNotNull(second);

            assertEquals(event, bus.decode(first));
            assertEquals(event, bus.decode(second));

        } finally {

            try {
                admin.deleteQueue(notifications.getName());
                admin.deleteQueue(reconciliation.getName());
            } finally {
                connection.destroy();
            }
        }
    }
}
