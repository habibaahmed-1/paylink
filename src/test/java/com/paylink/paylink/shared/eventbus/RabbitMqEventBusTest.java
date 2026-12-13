package com.paylink.paylink.shared.eventbus;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import com.paylink.paylink.shared.events.PaymentEvent;

class RabbitMqEventBusTest {

    record TestPaymentEvent(
            String eventId,
            String paymentReference,
            String routingKey
    ) implements PaymentEvent {}

    @Test
    void shouldPublishPaymentEvent() {

        RabbitTemplate rabbitTemplate =
                mock(RabbitTemplate.class);

        RabbitMqEventBus bus =
                new RabbitMqEventBus(rabbitTemplate);

        PaymentEvent event = new TestPaymentEvent(
                "EVT-001",
                "PAY-001",
                "payment.completed"
        );

        bus.publish(event);

        ArgumentCaptor<Message> captor =
                ArgumentCaptor.forClass(Message.class);

        verify(rabbitTemplate).send(
                eq(RabbitMqConfig.EXCHANGE),
                eq("payment.completed"),
                captor.capture()
        );

        Message message = captor.getValue();

        assertEquals(
                "PAY-001",
                new String(
                        message.getBody(),
                        StandardCharsets.UTF_8
                )
        );

        assertEquals(
                "EVT-001",
                message.getMessageProperties().getMessageId()
        );

        assertEquals(
                MessageDeliveryMode.PERSISTENT,
                message.getMessageProperties().getDeliveryMode()
        );
    }

    @Test
    void shouldRejectUnsupportedEvent() {

        RabbitTemplate rabbitTemplate =
                mock(RabbitTemplate.class);

        RabbitMqEventBus bus =
                new RabbitMqEventBus(rabbitTemplate);

        assertThrows(
                IllegalArgumentException.class,
                () -> bus.publish("Invalid Event")
        );

        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void shouldDispatchReceivedEventToSubscriber() {

        RabbitTemplate rabbitTemplate =
                mock(RabbitTemplate.class);

        RabbitMqEventBus bus =
                new RabbitMqEventBus(rabbitTemplate);

        java.util.List<TestPaymentEvent> received =
                new java.util.ArrayList<>();

        bus.subscribe(
                TestPaymentEvent.class,
                received::add
        );

        TestPaymentEvent event = new TestPaymentEvent(
                "EVT-002",
                "PAY-002",
                "payment.completed"
        );

        bus.dispatchReceivedEvent(event);

        assertEquals(1, received.size());
        assertEquals(event, received.get(0));
    }
}
