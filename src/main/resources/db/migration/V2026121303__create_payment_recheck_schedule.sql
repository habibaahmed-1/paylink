CREATE TABLE payment_recheck_schedule (
                                          payment_reference VARCHAR(64) PRIMARY KEY
                                              REFERENCES payments (payment_reference),

                                          biller_code VARCHAR(64) NOT NULL,
                                          accepted_at TIMESTAMP WITH TIME ZONE,
                                          unknown_since TIMESTAMP WITH TIME ZONE,

                                          completed_rechecks INTEGER NOT NULL DEFAULT 0
                                              CHECK (completed_rechecks BETWEEN 0 AND 3),

                                          next_check_at TIMESTAMP WITH TIME ZONE NOT NULL,

                                          CHECK (accepted_at IS NOT NULL OR unknown_since IS NOT NULL)
);

CREATE INDEX idx_payment_recheck_schedule_due
    ON payment_recheck_schedule (next_check_at);