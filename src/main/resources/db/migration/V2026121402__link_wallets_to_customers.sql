ALTER TABLE wallets
ADD COLUMN customer_id BIGINT REFERENCES customers(id);

ALTER TABLE wallets
ADD CONSTRAINT uq_wallet_customer UNIQUE (customer_id);
