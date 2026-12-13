package com.paylink.paylink.shared.eventbus;

import java.util.function.Consumer;

public interface EventBus {

    void publish(Object event);

    <T> void subscribe(
            Class<T> eventType,
            Consumer<T> handler
    );
}
