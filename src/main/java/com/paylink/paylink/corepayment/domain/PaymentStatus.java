package com.paylink.paylink.corepayment.domain;

public enum PaymentStatus {
    INITIATED,
    FUNDS_HELD,
    SENT_TO_BILLER,
    COMPLETED,
    FAILED,
    UNKNOWN,
    REJECTED,
    REFUNDED;

    public boolean canMoveTo(PaymentStatus next) {
        return switch (this) {
            case INITIATED -> next == FUNDS_HELD || next == REJECTED;
            case FUNDS_HELD -> next == SENT_TO_BILLER;
            case SENT_TO_BILLER -> next == COMPLETED || next == FAILED || next == UNKNOWN;
            case UNKNOWN -> next == COMPLETED || next == FAILED;
            case FAILED -> next == REFUNDED;
            case COMPLETED, REJECTED, REFUNDED -> false;
        };
    }

    public boolean countsTowardDailyLimit() {
        return this == FUNDS_HELD
                || this == SENT_TO_BILLER
                || this == UNKNOWN
                || this == COMPLETED;
    }
}