CREATE TABLE notification_delivery (
                                       delivery_id UUID PRIMARY KEY,
                                       channel VARCHAR(8) NOT NULL CHECK (channel IN ('SMS', 'EMAIL')),
                                       destination TEXT NOT NULL,
                                       message_body TEXT NOT NULL,
                                       attempt_count INTEGER NOT NULL CHECK (attempt_count BETWEEN 0 AND 4),
                                       delivery_status VARCHAR(16) NOT NULL
                                           CHECK (delivery_status IN ('PENDING', 'DELIVERED', 'UNDELIVERED')),
                                       next_attempt_ms BIGINT
);

CREATE INDEX idx_notification_delivery_due
    ON notification_delivery (delivery_status, next_attempt_ms);