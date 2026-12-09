ALTER TABLE billers ADD COLUMN IF NOT EXISTS promo_start TIMESTAMP WITH TIME ZONE;
ALTER TABLE billers ADD COLUMN IF NOT EXISTS promo_end TIMESTAMP WITH TIME ZONE;

CREATE TABLE IF NOT EXISTS system_limit_configs (
    id VARCHAR(30) PRIMARY KEY,
    daily_limit_basic NUMERIC(12, 2) NOT NULL,
    daily_limit_verified NUMERIC(12, 2) NOT NULL,
    min_payment_amount NUMERIC(12, 2) NOT NULL,
    max_payment_amount NUMERIC(12, 2) NOT NULL,
    velocity_max_payments INT NOT NULL,
    velocity_window_seconds INT NOT NULL,
    velocity_block_minutes INT NOT NULL
);

INSERT INTO system_limit_configs (
    id, daily_limit_basic, daily_limit_verified,
    min_payment_amount, max_payment_amount,
    velocity_max_payments, velocity_window_seconds, velocity_block_minutes
) VALUES (
    'DEFAULT', 5000.00, 30000.00, 5.00, 10000.00, 5, 60, 10
) ON CONFLICT (id) DO NOTHING;

CREATE TABLE IF NOT EXISTS catalog_audit_logs (
    id UUID PRIMARY KEY,
    actor VARCHAR(100) NOT NULL,
    action VARCHAR(80) NOT NULL,
    target_id VARCHAR(100) NOT NULL,
    details VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
