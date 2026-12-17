package com.paylink.paylink.shared.eventbus;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.paylink.paylink.shared.events.PaymentOutcomeNotification;
import com.paylink.paylink.shared.events.RabbitPaymentEvent;

@Component
@ConditionalOnProperty(
        name = "paylink.eventbus.rabbit.enabled",
        havingValue = "true"
)
public class PaymentEventBridge {

    private final RabbitMqEventBus eventBus;

    public PaymentEventBridge(RabbitMqEventBus eventBus) {
        this.eventBus = eventBus;
    }

    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT
    )
    public void onPaymentOutcome(
            PaymentOutcomeNotification event
    ) {

        switch (event.status()) {
            case COMPLETED, FAILED, UNKNOWN ->
                    eventBus.publish(
                            RabbitPaymentEvent.from(event)
                    );

            default -> {
                // Ignore non-outcome states.
            }
        }
    }
}