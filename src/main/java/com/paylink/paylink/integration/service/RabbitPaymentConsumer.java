package com.paylink.paylink.integration.service;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.paylink.paylink.shared.eventbus.RabbitMqConfig;
import com.paylink.paylink.shared.eventbus.RabbitMqEventBus;
import com.paylink.paylink.shared.events.RabbitPaymentEvent;

@Component
@ConditionalOnProperty(
        name = "paylink.eventbus.rabbit.enabled",
        havingValue = "true"
)
public class RabbitPaymentConsumer {

    private final RabbitMqEventBus eventBus;

    public RabbitPaymentConsumer(RabbitMqEventBus eventBus) {
        this.eventBus = eventBus;
    }

    @RabbitListener(
            queues = RabbitMqConfig.NOTIFICATIONS_QUEUE
    )
    public void receiveNotification(Message message) {

        RabbitPaymentEvent event = eventBus.decode(message);

        eventBus.dispatchReceivedEvent(event);
    }
}
