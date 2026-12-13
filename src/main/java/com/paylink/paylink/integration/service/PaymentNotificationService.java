package com.paylink.paylink.integration.service;

import com.paylink.paylink.corepayment.domain.PaymentStatus;

import java.util.Objects;

public class PaymentNotificationService {

    public enum Channel {
        SMS, PUSH
    }

    public enum Delivery {
        DELIVERED, FAILED, SKIPPED
    }

    public record Recipient(String mobileNumber, String pushToken, boolean guest) {}

    public record Result(Delivery sms, Delivery push) {}

    @FunctionalInterface
    public interface Gateway {
        // Return true when the provider accepts the message for delivery.
        boolean send(Channel channel, String destination, String message);
    }

    private final Gateway gateway;

    public PaymentNotificationService(Gateway gateway) {
        this.gateway = Objects.requireNonNull(gateway);
    }

    public Result notifyCustomer(
            String paymentReference,
            PaymentStatus status,
            String failureReason,
            Recipient recipient
    ) {
        String message = switch (status) {
            case COMPLETED -> "Payment " + paymentReference + " completed successfully.";
            case FAILED -> failureMessage(paymentReference, failureReason);
            case UNKNOWN -> "Payment " + paymentReference + " is still processing.";
            default -> null;
        };

        if (message == null) {
            return new Result(Delivery.SKIPPED, Delivery.SKIPPED);
        }

        Delivery sms = deliver(Channel.SMS, recipient.mobileNumber(), message);
        Delivery push = recipient.guest()
                ? Delivery.SKIPPED
                : deliver(Channel.PUSH, recipient.pushToken(), message);
        return new Result(sms, push);
    }

    private Delivery deliver(Channel channel, String destination, String message) {
        if (destination == null || destination.isBlank()) {
            return Delivery.SKIPPED;
        }

        try {
            return gateway.send(channel, destination, message)
                    ? Delivery.DELIVERED
                    : Delivery.FAILED;
        } catch (RuntimeException providerError) {
            return Delivery.FAILED;
        }
    }

    private static String failureMessage(String reference, String reason) {
        String message = "Payment " + reference + " failed.";
        if (reason == null || reason.isBlank()) {
            return message;
        }

        String detail = reason.strip();
        if ("OVERPAYMENT".equals(detail)) {
            detail = "Payment amount exceeds the bill amount.";
        }
        return message + " " + detail;
    }
}