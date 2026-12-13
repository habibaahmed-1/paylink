package com.paylink.paylink.shared.eventbus;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
@Configuration
public class RabbitMqConfig {

    public static final String EXCHANGE =
            "paylink.events";

    public static final String NOTIFICATIONS_QUEUE =
            "paylink.notifications";

    public static final String RECONCILIATION_QUEUE =
            "paylink.reconciliation";

    public static final String PAYMENT_ROUTING_KEY =
            "payment.#";

    @Bean
    public TopicExchange paymentExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue notificationsQueue() {
        return new Queue(NOTIFICATIONS_QUEUE, true);
    }

    @Bean
    public Queue reconciliationQueue() {
        return new Queue(RECONCILIATION_QUEUE, true);
    }

    @Bean
    public Binding notificationsBinding() {
        return BindingBuilder
                .bind(notificationsQueue())
                .to(paymentExchange())
                .with(PAYMENT_ROUTING_KEY);
    }

    @Bean
    public Binding reconciliationBinding() {
        return BindingBuilder
                .bind(reconciliationQueue())
                .to(paymentExchange())
                .with(PAYMENT_ROUTING_KEY);
    }

    @Bean
    @ConditionalOnProperty(
            name = "paylink.eventbus.rabbit.enabled",
            havingValue = "true"
    )
    public RabbitMqEventBus rabbitMqEventBus(
            RabbitTemplate rabbitTemplate
    ) {
        return new RabbitMqEventBus(rabbitTemplate);
    }
}