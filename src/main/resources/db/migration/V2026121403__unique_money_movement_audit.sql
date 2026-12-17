ALTER TABLE payment_audit_log
ADD CONSTRAINT uq_audit_money_movement
UNIQUE (event_kind, wallet_id, payment_reference, action);