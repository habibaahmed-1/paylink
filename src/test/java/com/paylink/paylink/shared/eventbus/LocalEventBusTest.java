package com.paylink.paylink.shared.eventbus;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class LocalEventBusTest {

    record PaymentCompleted(String reference) {}

    record PaymentFailed(String reference) {}

    @Test
    void shouldDeliverEventToSubscriber() {

        EventBus bus = new LocalEventBus();

        List<PaymentCompleted> received = new ArrayList<>();

        bus.subscribe(
                PaymentCompleted.class,
                received::add
        );

        bus.publish(new PaymentCompleted("PAY-001"));

        assertEquals(1, received.size());

        assertEquals(
                "PAY-001",
                received.get(0).reference()
        );
    }

    @Test
    void shouldNotifyMultipleSubscribers() {

        EventBus bus = new LocalEventBus();

        List<PaymentCompleted> notifications =
                new ArrayList<>();

        List<PaymentCompleted> reconciliation =
                new ArrayList<>();

        bus.subscribe(
                PaymentCompleted.class,
                notifications::add
        );

        bus.subscribe(
                PaymentCompleted.class,
                reconciliation::add
        );

        bus.publish(new PaymentCompleted("PAY-002"));

        assertEquals(1, notifications.size());

        assertEquals(1, reconciliation.size());
    }

    @Test
    void shouldOnlyNotifyMatchingEventType() {

        EventBus bus = new LocalEventBus();

        List<PaymentFailed> failures = new ArrayList<>();

        bus.subscribe(
                PaymentFailed.class,
                failures::add
        );

        bus.publish(new PaymentCompleted("PAY-003"));

        assertTrue(failures.isEmpty());
    }

    @Test
    void shouldAllowPublishingWithoutSubscribers() {

        EventBus bus = new LocalEventBus();

        assertDoesNotThrow(() ->
                bus.publish(new PaymentCompleted("PAY-004"))
        );
    }
}
