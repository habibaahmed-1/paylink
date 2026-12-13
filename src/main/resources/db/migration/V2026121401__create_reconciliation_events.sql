CREATE TABLE reconciliation_events (
    event_id VARCHAR(128) PRIMARY KEY,
    payment_reference VARCHAR(128) NOT NULL,
    payment_status VARCHAR(30) NOT NULL,
    failure_reason TEXT,
    received_at TIMESTAMP WITH TIME ZONE
        NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_reconciliation_events_payment
    ON reconciliation_events(payment_reference);