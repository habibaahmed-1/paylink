CREATE TABLE IF NOT EXISTS refund_requests (
    id                BIGSERIAL PRIMARY KEY,
    refund_reference  VARCHAR(64)  NOT NULL UNIQUE,
    payment_reference VARCHAR(64)  NOT NULL,
    customer_id       BIGINT       NOT NULL,
    amount            NUMERIC(19,2) NOT NULL,
    reason            VARCHAR(500),
    status            VARCHAR(20)  NOT NULL,
    decided_by        VARCHAR(100),
    decision_note     VARCHAR(500),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    decided_at        TIMESTAMP WITH TIME ZONE
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_refund_active_per_payment
    ON refund_requests (payment_reference)
    WHERE status IN ('PENDING', 'APPROVED');