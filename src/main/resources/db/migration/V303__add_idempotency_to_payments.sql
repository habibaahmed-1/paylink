ALTER TABLE payments ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(100);
ALTER TABLE payments ADD COLUMN IF NOT EXISTS request_fingerprint VARCHAR(64);
ALTER TABLE payments ADD COLUMN IF NOT EXISTS reason_code VARCHAR(64);

CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_customer_idempotency
    ON payments (customer_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;