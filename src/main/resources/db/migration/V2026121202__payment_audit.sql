CREATE TABLE payment_audit_log (
                                   id UUID PRIMARY KEY,
                                   event_kind VARCHAR(20) NOT NULL,
                                   action VARCHAR(80) NOT NULL,
                                   actor VARCHAR(100) NOT NULL,
                                   target_type VARCHAR(40) NOT NULL,
                                   target_id VARCHAR(100) NOT NULL,
                                   payment_reference VARCHAR(100),
                                   wallet_id BIGINT,
                                   amount NUMERIC(19, 2),
                                   currency VARCHAR(3),
                                   reason TEXT NOT NULL,
                                   occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,

                                   CONSTRAINT chk_payment_audit_event_kind
                                       CHECK (event_kind IN ('MONEY_MOVEMENT', 'STAFF_ACTION')),

                                   CONSTRAINT chk_payment_audit_movement_fields
                                       CHECK (
                                           event_kind <> 'MONEY_MOVEMENT'
                                               OR (
                                               wallet_id IS NOT NULL
                                                   AND amount IS NOT NULL
                                                   AND amount > 0
                                                   AND currency IS NOT NULL
                                               )
                                           )
);

CREATE INDEX idx_payment_audit_reference
    ON payment_audit_log (payment_reference, occurred_at);

CREATE INDEX idx_payment_audit_target
    ON payment_audit_log (target_type, target_id, occurred_at);