UPDATE service_fee_configs
SET strategy_type = 'FIXED',
    fixed_amount = 2.50,
    percentage_rate = NULL,
    minimum_fee = NULL,
    tier_threshold = NULL,
    lower_tier_fee = NULL,
    upper_tier_fee = NULL,
    agent_commission_rate = 0.4000
WHERE service_id = '11111111-1111-1111-1111-111111111101';

UPDATE service_fee_configs
SET agent_commission_rate = 0.4000
WHERE service_id = '11111111-1111-1111-1111-111111111102';

UPDATE service_fee_configs
SET percentage_rate = 0.0150,
    minimum_fee = 1.00,
    agent_commission_rate = 0.4000
WHERE service_id = '11111111-1111-1111-1111-111111111103';
