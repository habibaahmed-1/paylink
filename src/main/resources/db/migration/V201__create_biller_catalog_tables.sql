CREATE TABLE IF NOT EXISTS billers (
    code VARCHAR(50) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    category VARCHAR(30) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS biller_services (
    service_id UUID PRIMARY KEY,
    biller_code VARCHAR(50) NOT NULL REFERENCES billers(code),
    name VARCHAR(150) NOT NULL,
    required_input_field VARCHAR(80) NOT NULL,
    min_amount NUMERIC(12, 2) NOT NULL,
    max_amount NUMERIC(12, 2) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS service_fee_configs (
    service_id UUID PRIMARY KEY REFERENCES biller_services(service_id),
    strategy_type VARCHAR(20) NOT NULL,
    fixed_amount NUMERIC(12, 2),
    percentage_rate NUMERIC(8, 4),
    minimum_fee NUMERIC(12, 2),
    tier_threshold NUMERIC(12, 2),
    lower_tier_fee NUMERIC(12, 2),
    upper_tier_fee NUMERIC(12, 2),
    agent_commission_rate NUMERIC(8, 4) NOT NULL DEFAULT 0.0000,
    promo_start TIMESTAMP WITH TIME ZONE,
    promo_end TIMESTAMP WITH TIME ZONE
);

INSERT INTO billers (code, name, category, active) VALUES
    ('ELECTRO_CO', 'ElectroCo Electricity', 'ELECTRICITY', TRUE),
    ('AQUA_CO', 'AquaCo Water Utility', 'WATER', TRUE),
    ('TOPUP_NET', 'TopUpNet Telecom', 'MOBILE_TOPUP', TRUE)
ON CONFLICT (code) DO NOTHING;

INSERT INTO biller_services (service_id, biller_code, name, required_input_field, min_amount, max_amount, active) VALUES
    ('11111111-1111-1111-1111-111111111101', 'ELECTRO_CO', 'Electricity Postpaid Bill', 'meterNumber', 10.00, 10000.00, TRUE),
    ('11111111-1111-1111-1111-111111111102', 'AQUA_CO', 'Monthly Water Bill', 'subscriptionNumber', 10.00, 5000.00, TRUE),
    ('11111111-1111-1111-1111-111111111103', 'TOPUP_NET', 'Mobile Prepaid Recharge', 'phoneNumber', 5.00, 1000.00, TRUE)
ON CONFLICT (service_id) DO NOTHING;

INSERT INTO service_fee_configs (service_id, strategy_type, fixed_amount, percentage_rate, minimum_fee, tier_threshold, lower_tier_fee, upper_tier_fee, agent_commission_rate) VALUES
    ('11111111-1111-1111-1111-111111111101', 'TIERED', NULL, NULL, NULL, 500.00, 3.00, 10.00, 0.2000),
    ('11111111-1111-1111-1111-111111111102', 'FIXED', 2.50, NULL, NULL, NULL, NULL, NULL, 0.1500),
    ('11111111-1111-1111-1111-111111111103', 'PERCENTAGE', NULL, 0.0200, 1.00, NULL, NULL, NULL, 0.1000)
ON CONFLICT (service_id) DO NOTHING;
