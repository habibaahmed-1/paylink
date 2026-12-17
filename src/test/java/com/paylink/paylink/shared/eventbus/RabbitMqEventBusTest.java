package com.paylink.paylink.shared.eventbus;

import java.util.ArrayList;
import java.util.List;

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

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.shared.events.RabbitPaymentEvent;

class RabbitMqEventBusTest {

    @Test
    void shouldPublishAndDecodePaymentEvent() {

        RabbitTemplate rabbitTemplate =
                mock(RabbitTemplate.class);

        RabbitMqEventBus bus =
                new RabbitMqEventBus(rabbitTemplate);

        RabbitPaymentEvent event = new RabbitPaymentEvent(
                "EVT-001",
                "PAY-001",
                PaymentStatus.FAILED,
                "Biller rejected payment"
        );

        bus.publish(event);

        ArgumentCaptor<Message> captor =
                ArgumentCaptor.forClass(Message.class);

        verify(rabbitTemplate).send(
                eq(RabbitMqConfig.EXCHANGE),
                eq("payment.failed"),
                captor.capture()
        );

        Message message = captor.getValue();

        assertEquals(
                "EVT-001",
                message.getMessageProperties().getMessageId()
        );

        assertEquals(
                "application/json",
                message.getMessageProperties().getContentType()
        );

        assertEquals(
                MessageDeliveryMode.PERSISTENT,
                message.getMessageProperties().getDeliveryMode()
        );

        RabbitPaymentEvent decoded = bus.decode(message);

        assertEquals(event, decoded);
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

        List<RabbitPaymentEvent> received =
                new ArrayList<>();

        bus.subscribe(
                RabbitPaymentEvent.class,
                received::add
        );

        RabbitPaymentEvent event = new RabbitPaymentEvent(
                "EVT-002",
                "PAY-002",
                PaymentStatus.COMPLETED,
                null
        );

        bus.dispatchReceivedEvent(event);

        assertEquals(1, received.size());
        assertEquals(event, received.get(0));
    }
}