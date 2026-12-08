CREATE TABLE order_return_decision_event (
    id UUID NOT NULL PRIMARY KEY,
    return_request_id UUID NOT NULL,
    operator_member_id UUID NOT NULL,
    idempotency_key VARCHAR(36) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    decision VARCHAR(16) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_order_return_decision_request FOREIGN KEY (return_request_id)
        REFERENCES order_return_request (id),
    CONSTRAINT fk_order_return_decision_operator FOREIGN KEY (operator_member_id)
        REFERENCES member_account (id),
    CONSTRAINT uq_order_return_decision_operator_key
        UNIQUE (return_request_id, operator_member_id, idempotency_key),
    CONSTRAINT uq_order_return_decision_once UNIQUE (return_request_id),
    CONSTRAINT ck_order_return_decision_key CHECK (
        idempotency_key ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
    ),
    CONSTRAINT ck_order_return_decision_fingerprint CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_order_return_decision_value CHECK (decision IN ('ACCEPTED', 'REJECTED'))
);

CREATE INDEX idx_order_return_decision_request_id
    ON order_return_decision_event (return_request_id, occurred_at);
