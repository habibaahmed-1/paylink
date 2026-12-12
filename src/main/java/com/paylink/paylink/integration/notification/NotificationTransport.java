package com.paylink.paylink.integration.notification;

import java.util.UUID;

@FunctionalInterface
public interface NotificationTransport {

    enum Channel {
        SMS,
        EMAIL,
        PUSH
    }

    // Reuse the same delivery ID for every retry of this notification.
    boolean send(UUID deliveryId, Channel channel, String destination, String message);
}