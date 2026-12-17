package com.paylink.paylink.shared.eventbus;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public class LocalEventBus implements EventBus {

    private final Map<Class<?>, List<Consumer<Object>>> subscribers =
            new ConcurrentHashMap<>();

    @Override
    public <T> void subscribe(
            Class<T> eventType,
            Consumer<T> handler
    ) {

        Objects.requireNonNull(eventType);
        Objects.requireNonNull(handler);

        subscribers.computeIfAbsent(
                eventType,
                key -> new CopyOnWriteArrayList<>()
        ).add(event -> handler.accept(eventType.cast(event)));
    }

    @Override
    public void publish(Object event) {

        Objects.requireNonNull(event);

        List<Consumer<Object>> handlers =
                subscribers.getOrDefault(
                        event.getClass(),
                        List.of()
                );

        for (Consumer<Object> handler : handlers) {
            handler.accept(event);
        }
    }
}
