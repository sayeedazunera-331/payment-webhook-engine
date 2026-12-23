CREATE TABLE payments (
                          id UNIQUEIDENTIFIER PRIMARY KEY DEFAULT NEWID(),
                          idempotency_key VARCHAR(100) NOT NULL UNIQUE,
                          merchant_id VARCHAR(64) NOT NULL,
                          amount DECIMAL(19, 4) NOT NULL,
                          currency VARCHAR(3) NOT NULL,
                          status VARCHAR(32) NOT NULL, -- INITIATED, AUTHORIZED, CAPTURED, FAILED
                          provider_ref VARCHAR(128) NULL,
                          version INT NOT NULL DEFAULT 0,
                          created_at DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
                          updated_at DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME()
);

CREATE INDEX idx_payments_merchant_status ON payments(merchant_id, status);

CREATE TABLE payment_audit_logs (
                                    id BIGINT IDENTITY(1,1) PRIMARY KEY,
                                    payment_id UNIQUEIDENTIFIER NOT NULL,
                                    previous_status VARCHAR(32) NULL,
                                    new_status VARCHAR(32) NOT NULL,
                                    reason VARCHAR(255) NULL,
                                    created_at DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
                                    CONSTRAINT fk_audit_payment FOREIGN KEY (payment_id) REFERENCES payments(id)
);

CREATE INDEX idx_audit_payment_id ON payment_audit_logs(payment_id);
