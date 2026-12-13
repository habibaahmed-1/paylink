package com.paylink.paylink.shared.eventbus;

import com.paylink.paylink.shared.events.PaymentEvent;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.function.Consumer;

public class RabbitMqEventBus implements EventBus {

    private final RabbitTemplate rabbitTemplate;

    private final LocalEventBus localEventBus =
            new LocalEventBus();

    public RabbitMqEventBus(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @Override
    public void publish(Object event) {

        Objects.requireNonNull(event);

        if (!(event instanceof PaymentEvent paymentEvent)) {
            throw new IllegalArgumentException(
                    "Unsupported event type"
            );
        }

        Message message = MessageBuilder
                .withBody(
                    paymentEvent.paymentReference()
                        .getBytes(StandardCharsets.UTF_8)
                )
                .setMessageId(paymentEvent.eventId())
                .setContentType("text/plain")
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();

        rabbitTemplate.send(
                RabbitMqConfig.EXCHANGE,
                paymentEvent.routingKey(),
                message
        );
    }

    @Override
    public <T> void subscribe(
            Class<T> eventType,
            Consumer<T> handler
    ) {
        localEventBus.subscribe(eventType, handler);
    }

    public void dispatchReceivedEvent(PaymentEvent event) {
        localEventBus.publish(event);
    }
}