CREATE TABLE payment_notification_recipients (
                                                 payment_reference VARCHAR(64) PRIMARY KEY
                                                     REFERENCES payments (payment_reference),

                                                 mobile_number VARCHAR(32),
                                                 push_token TEXT,
                                                 guest BOOLEAN NOT NULL,

                                                 CHECK (guest = FALSE OR push_token IS NULL)
);