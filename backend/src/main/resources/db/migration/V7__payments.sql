CREATE TABLE payment_submission (
    id UUID NOT NULL PRIMARY KEY,
    member_id UUID NOT NULL,
    order_id UUID NOT NULL,
    operation VARCHAR(32) NOT NULL,
    idempotency_key VARCHAR(36) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_payment_submission_member FOREIGN KEY (member_id) REFERENCES member_account (id),
    CONSTRAINT fk_payment_submission_order FOREIGN KEY (order_id) REFERENCES customer_order (id),
    CONSTRAINT ck_payment_submission_operation CHECK (operation = 'PAY_ORDER'),
    CONSTRAINT ck_payment_submission_key CHECK (
        idempotency_key ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
    ),
    CONSTRAINT ck_payment_submission_fingerprint CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_payment_submission_status CHECK (
        status IN (
            'NOT_REQUIRED', 'PROCESSING', 'UNKNOWN', 'DECLINED', 'SUCCEEDED',
            'EXPIRED', 'COMPENSATION_PENDING', 'COMPENSATED'
        )
    ),
    CONSTRAINT ck_payment_submission_timestamps CHECK (updated_at >= created_at),
    CONSTRAINT uq_payment_submission_member_operation_key UNIQUE (member_id, operation, idempotency_key)
);

CREATE INDEX idx_payment_submission_member_id ON payment_submission (member_id);
CREATE INDEX idx_payment_submission_order_id ON payment_submission (order_id);

CREATE TABLE payment_attempt (
    id UUID NOT NULL PRIMARY KEY,
    submission_id UUID NOT NULL,
    order_id UUID NOT NULL,
    member_id UUID NOT NULL,
    method VARCHAR(32) NOT NULL,
    amount NUMERIC(38, 2) NOT NULL,
    currency_code CHAR(3) NOT NULL,
    status VARCHAR(32) NOT NULL,
    gateway_reference VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    CONSTRAINT fk_payment_attempt_submission FOREIGN KEY (submission_id)
        REFERENCES payment_submission (id),
    CONSTRAINT fk_payment_attempt_order FOREIGN KEY (order_id) REFERENCES customer_order (id),
    CONSTRAINT fk_payment_attempt_member FOREIGN KEY (member_id) REFERENCES member_account (id),
    CONSTRAINT ck_payment_attempt_method CHECK (
        method IN ('CREDIT_CARD', 'DEBIT_CARD', 'UPI', 'EXTERNAL_WALLET')
    ),
    CONSTRAINT ck_payment_attempt_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_payment_attempt_currency CHECK (currency_code = 'INR'),
    CONSTRAINT ck_payment_attempt_status CHECK (status IN ('PROCESSING', 'UNKNOWN', 'DECLINED', 'CAPTURED')),
    CONSTRAINT ck_payment_attempt_timestamps CHECK (
        updated_at >= created_at AND (completed_at IS NULL OR completed_at >= created_at)
    ),
    CONSTRAINT uq_payment_attempt_submission UNIQUE (submission_id)
);

CREATE INDEX idx_payment_attempt_submission_id ON payment_attempt (submission_id);
CREATE INDEX idx_payment_attempt_order_id ON payment_attempt (order_id);
CREATE INDEX idx_payment_attempt_member_id ON payment_attempt (member_id);
CREATE UNIQUE INDEX uq_payment_attempt_active_order
    ON payment_attempt (order_id)
    WHERE status IN ('PROCESSING', 'UNKNOWN', 'CAPTURED');

CREATE TABLE payment_refund (
    id UUID NOT NULL PRIMARY KEY,
    payment_id UUID NOT NULL,
    operation VARCHAR(32) NOT NULL,
    idempotency_key VARCHAR(36) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    amount NUMERIC(38, 2) NOT NULL,
    status VARCHAR(32) NOT NULL,
    gateway_reference VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    CONSTRAINT fk_payment_refund_payment FOREIGN KEY (payment_id) REFERENCES payment_attempt (id),
    CONSTRAINT ck_payment_refund_operation CHECK (operation IN ('REFUND', 'COMPENSATION')),
    CONSTRAINT ck_payment_refund_key CHECK (
        idempotency_key ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
    ),
    CONSTRAINT ck_payment_refund_fingerprint CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_payment_refund_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_payment_refund_status CHECK (status IN ('PROCESSING', 'UNKNOWN', 'FAILED', 'SUCCEEDED')),
    CONSTRAINT ck_payment_refund_timestamps CHECK (
        updated_at >= created_at AND (completed_at IS NULL OR completed_at >= created_at)
    ),
    CONSTRAINT uq_payment_refund_payment_operation_key UNIQUE (payment_id, operation, idempotency_key)
);

CREATE INDEX idx_payment_refund_payment_id ON payment_refund (payment_id);
