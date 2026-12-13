package com.paylink.paylink.corepayment.pattern.state;

import com.paylink.paylink.corepayment.domain.PaymentStatus;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public final class PaymentStates {

    private static final Map<PaymentStatus, PaymentState> STATES = new EnumMap<>(PaymentStatus.class);

    static {
        register(new Initiated());
        register(new FundsHeld());
        register(new SentToBiller());
        register(new Unknown());
        register(new Completed());
        register(new Failed());
        register(new Rejected());
        register(new Refunded());
    }

    private PaymentStates() {
    }

    public static PaymentState of(PaymentStatus status) {
        return STATES.get(status);
    }

    private static void register(PaymentState state) {
        STATES.put(state.status(), state);
    }

    private abstract static class Base implements PaymentState {
        private final PaymentStatus status;
        private final Set<PaymentStatus> next;

        Base(PaymentStatus status, PaymentStatus... next) {
            this.status = status;
            this.next = EnumSet.noneOf(PaymentStatus.class);
            this.next.addAll(java.util.List.of(next));
        }

        @Override
        public PaymentStatus status() {
            return status;
        }

        @Override
        public Set<PaymentStatus> allowedNext() {
            return next;
        }
    }

    private static final class Initiated extends Base {
        Initiated() {
            super(PaymentStatus.INITIATED, PaymentStatus.FUNDS_HELD, PaymentStatus.REJECTED);
        }
    }

    private static final class FundsHeld extends Base {
        FundsHeld() {
            super(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER);
        }

        @Override
        public boolean countsTowardDailyLimit() {
            return true;
        }
    }

    private static final class SentToBiller extends Base {
        SentToBiller() {
            super(PaymentStatus.SENT_TO_BILLER, PaymentStatus.COMPLETED,
                    PaymentStatus.FAILED, PaymentStatus.UNKNOWN);
        }

        @Override
        public boolean countsTowardDailyLimit() {
            return true;
        }

        @Override
        public boolean acceptsBillerOutcome() {
            return true;
        }
    }

    private static final class Unknown extends Base {
        Unknown() {
            super(PaymentStatus.UNKNOWN, PaymentStatus.COMPLETED, PaymentStatus.FAILED);
        }

        @Override
        public boolean countsTowardDailyLimit() {
            return true;
        }

        @Override
        public boolean acceptsBillerOutcome() {
            return true;
        }
    }

    private static final class Completed extends Base {
        Completed() {
            super(PaymentStatus.COMPLETED);
        }

        @Override
        public boolean countsTowardDailyLimit() {
            return true;
        }
    }

    private static final class Failed extends Base {
        Failed() {
            super(PaymentStatus.FAILED, PaymentStatus.REFUNDED);
        }
    }

    private static final class Rejected extends Base {
        Rejected() {
            super(PaymentStatus.REJECTED);
        }
    }

    private static final class Refunded extends Base {
        Refunded() {
            super(PaymentStatus.REFUNDED);
        }
    }
}