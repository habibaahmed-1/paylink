package com.paylink.paylink.shared.eventbus;

import java.util.Objects;
import java.util.function.Consumer;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import com.paylink.paylink.shared.events.PaymentEvent;
import com.paylink.paylink.shared.events.PaymentOutcomeNotification;
import com.paylink.paylink.shared.events.RabbitPaymentEvent;

import tools.jackson.databind.json.JsonMapper;

public class RabbitMqEventBus implements EventBus {

    private final RabbitTemplate rabbitTemplate;

    private final JsonMapper jsonMapper =
            JsonMapper.builder().build();

    private final LocalEventBus localEventBus =
            new LocalEventBus();

    public RabbitMqEventBus(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @Override
    public void publish(Object event) {

        Objects.requireNonNull(event);

        RabbitPaymentEvent payload;

        if (event instanceof PaymentEvent paymentEvent) {

            payload = RabbitPaymentEvent.from(paymentEvent);

        } else if (event instanceof PaymentOutcomeNotification outcome) {

            payload = RabbitPaymentEvent.from(outcome);

        } else {

            throw new IllegalArgumentException(
                    "Unsupported event type"
            );
        }

        byte[] body = jsonMapper.writeValueAsBytes(payload);

        Message message = MessageBuilder
                .withBody(body)
                .setMessageId(payload.eventId())
                .setContentType("application/json")
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();

        rabbitTemplate.send(
                RabbitMqConfig.EXCHANGE,
                payload.routingKey(),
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

    public RabbitPaymentEvent decode(Message message) {

        Objects.requireNonNull(message);

        return jsonMapper.readValue(
                message.getBody(),
                RabbitPaymentEvent.class
        );
    }

    public void dispatchReceivedEvent(RabbitPaymentEvent event) {
        localEventBus.publish(event);
    }
}