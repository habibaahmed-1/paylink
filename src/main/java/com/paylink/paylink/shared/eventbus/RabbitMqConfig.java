package com.paylink.paylink.shared.eventbus;

import org.springframework.amqp.core.*;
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
}