ALTER TABLE customer_order
    ADD COLUMN estimated_delivery_date DATE;

ALTER TABLE customer_order
    DROP CONSTRAINT ck_customer_order_status,
    DROP CONSTRAINT ck_customer_order_confirmation,
    ADD CONSTRAINT ck_customer_order_status CHECK (
        status IN ('PENDING_PAYMENT', 'CONFIRMED', 'EXPIRED', 'SHIPPED', 'DELIVERED', 'CANCELLED')
    ),
    ADD CONSTRAINT ck_customer_order_confirmation CHECK (
        (status IN ('CONFIRMED', 'SHIPPED', 'DELIVERED', 'CANCELLED')
            AND confirmed_at IS NOT NULL
            AND confirmed_at >= placed_at
            AND confirmed_at < expires_at)
        OR (status IN ('PENDING_PAYMENT', 'EXPIRED') AND confirmed_at IS NULL)
    );

ALTER TABLE order_status_history
    DROP CONSTRAINT ck_order_status_history_status,
    ADD CONSTRAINT ck_order_status_history_status CHECK (
        status IN ('PENDING_PAYMENT', 'CONFIRMED', 'EXPIRED', 'SHIPPED', 'DELIVERED', 'CANCELLED')
    );

CREATE TABLE order_cancellation (
    id UUID NOT NULL PRIMARY KEY,
    order_id UUID NOT NULL,
    member_id UUID NOT NULL,
    idempotency_key VARCHAR(36) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    accepted_at TIMESTAMPTZ NOT NULL,
    refund_status VARCHAR(32) NOT NULL,
    refund_amount NUMERIC(38, 2) NOT NULL,
    currency_code CHAR(3) NOT NULL,
    CONSTRAINT fk_order_cancellation_order FOREIGN KEY (order_id) REFERENCES customer_order (id),
    CONSTRAINT fk_order_cancellation_member FOREIGN KEY (member_id) REFERENCES member_account (id),
    CONSTRAINT uq_order_cancellation_order UNIQUE (order_id),
    CONSTRAINT uq_order_cancellation_member_key UNIQUE (member_id, order_id, idempotency_key),
    CONSTRAINT ck_order_cancellation_key CHECK (
        idempotency_key ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
    ),
    CONSTRAINT ck_order_cancellation_fingerprint CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_order_cancellation_refund_status CHECK (
        refund_status IN ('NOT_REQUIRED', 'PENDING', 'PROCESSING', 'UNKNOWN', 'FAILED', 'SUCCEEDED')
    ),
    CONSTRAINT ck_order_cancellation_refund_amount CHECK (refund_amount >= 0),
    CONSTRAINT ck_order_cancellation_currency CHECK (currency_code = 'INR')
);

CREATE INDEX idx_order_cancellation_member_id ON order_cancellation (member_id);

CREATE TABLE order_return_request (
    id UUID NOT NULL PRIMARY KEY,
    order_id UUID NOT NULL,
    member_id UUID NOT NULL,
    idempotency_key VARCHAR(36) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    reason VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    requested_at TIMESTAMPTZ NOT NULL,
    return_shipment_instructions VARCHAR(2000) NOT NULL,
    cash_refund_amount NUMERIC(38, 2),
    points_recredited BIGINT,
    refund_status VARCHAR(32) NOT NULL,
    CONSTRAINT fk_order_return_request_order FOREIGN KEY (order_id) REFERENCES customer_order (id),
    CONSTRAINT fk_order_return_request_member FOREIGN KEY (member_id) REFERENCES member_account (id),
    CONSTRAINT uq_order_return_request_member_key UNIQUE (member_id, order_id, idempotency_key),
    CONSTRAINT uq_order_return_request_fingerprint UNIQUE (order_id, request_fingerprint),
    CONSTRAINT ck_order_return_request_key CHECK (
        idempotency_key ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
    ),
    CONSTRAINT ck_order_return_request_fingerprint CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_order_return_request_reason CHECK (reason IN ('DAMAGED', 'DEFECTIVE', 'INCORRECT')),
    CONSTRAINT ck_order_return_request_status CHECK (
        status IN ('REQUESTED', 'IN_TRANSIT', 'RECEIVED', 'ACCEPTED', 'REJECTED', 'REFUND_PENDING', 'REFUNDED')
    ),
    CONSTRAINT ck_order_return_request_refund_status CHECK (
        refund_status IN ('NOT_STARTED', 'NOT_REQUIRED', 'PENDING', 'PROCESSING', 'UNKNOWN', 'FAILED', 'SUCCEEDED')
    ),
    CONSTRAINT ck_order_return_request_cash_nonnegative CHECK (
        cash_refund_amount IS NULL OR cash_refund_amount >= 0
    ),
    CONSTRAINT ck_order_return_request_points_nonnegative CHECK (
        points_recredited IS NULL OR points_recredited >= 0
    )
);

CREATE INDEX idx_order_return_request_order_id ON order_return_request (order_id);
CREATE INDEX idx_order_return_request_member_id ON order_return_request (member_id);

CREATE TABLE order_return_line (
    id UUID NOT NULL PRIMARY KEY,
    return_request_id UUID NOT NULL,
    order_line_id UUID NOT NULL,
    book_format_id UUID NOT NULL,
    requested_quantity BIGINT NOT NULL,
    accepted_quantity BIGINT,
    allocated_cash_refund NUMERIC(38, 2),
    allocated_points BIGINT,
    CONSTRAINT fk_order_return_line_request FOREIGN KEY (return_request_id)
        REFERENCES order_return_request (id),
    CONSTRAINT fk_order_return_line_order_line FOREIGN KEY (order_line_id) REFERENCES order_line (id),
    CONSTRAINT uq_order_return_line_request_format UNIQUE (return_request_id, book_format_id),
    CONSTRAINT ck_order_return_line_requested_positive CHECK (requested_quantity > 0),
    CONSTRAINT ck_order_return_line_accepted_quantity CHECK (
        accepted_quantity IS NULL OR accepted_quantity BETWEEN 0 AND requested_quantity
    ),
    CONSTRAINT ck_order_return_line_cash_nonnegative CHECK (
        allocated_cash_refund IS NULL OR allocated_cash_refund >= 0
    ),
    CONSTRAINT ck_order_return_line_points_nonnegative CHECK (
        allocated_points IS NULL OR allocated_points >= 0
    )
);

CREATE INDEX idx_order_return_line_request_id ON order_return_line (return_request_id);
CREATE INDEX idx_order_return_line_order_line_id ON order_return_line (order_line_id);

CREATE TABLE order_refund_work (
    id UUID NOT NULL PRIMARY KEY,
    order_id UUID NOT NULL,
    source_type VARCHAR(32) NOT NULL,
    source_id UUID NOT NULL,
    amount NUMERIC(38, 2) NOT NULL,
    currency_code CHAR(3) NOT NULL,
    status VARCHAR(32) NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    last_outcome_code VARCHAR(64),
    CONSTRAINT fk_order_refund_work_order FOREIGN KEY (order_id) REFERENCES customer_order (id),
    CONSTRAINT uq_order_refund_work_source UNIQUE (source_type, source_id),
    CONSTRAINT ck_order_refund_work_source_type CHECK (source_type IN ('CANCELLATION', 'RETURN')),
    CONSTRAINT ck_order_refund_work_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_order_refund_work_currency CHECK (currency_code = 'INR'),
    CONSTRAINT ck_order_refund_work_status CHECK (
        status IN ('PENDING', 'PROCESSING', 'UNKNOWN', 'FAILED', 'SUCCEEDED')
    ),
    CONSTRAINT ck_order_refund_work_attempt_count CHECK (attempt_count >= 0),
    CONSTRAINT ck_order_refund_work_timestamps CHECK (updated_at >= created_at)
);

CREATE INDEX idx_order_refund_work_order_id ON order_refund_work (order_id);
CREATE INDEX idx_order_refund_work_pending ON order_refund_work (status, updated_at, id);

CREATE TABLE shipment (
    id UUID NOT NULL PRIMARY KEY,
    order_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    recipient_name VARCHAR(120) NOT NULL,
    contact_phone VARCHAR(32) NOT NULL,
    address_line_1 VARCHAR(200) NOT NULL,
    address_line_2 VARCHAR(200),
    locality VARCHAR(120) NOT NULL,
    region VARCHAR(120) NOT NULL,
    postal_code VARCHAR(32) NOT NULL,
    country_code CHAR(2) NOT NULL,
    estimated_delivery_date DATE,
    zone_prefix VARCHAR(6),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_shipment_order FOREIGN KEY (order_id) REFERENCES customer_order (id),
    CONSTRAINT uq_shipment_order UNIQUE (order_id),
    CONSTRAINT ck_shipment_status CHECK (
        status IN ('PENDING_PAYMENT', 'READY', 'SHIPPED', 'DELIVERED', 'CANCELLED')
    ),
    CONSTRAINT ck_shipment_country_code CHECK (country_code ~ '^[A-Z]{2}$'),
    CONSTRAINT ck_shipment_zone_prefix CHECK (
        zone_prefix IS NULL OR zone_prefix ~ '^[0-9]{3,6}$'
    ),
    CONSTRAINT ck_shipment_timestamps CHECK (updated_at >= created_at)
);

CREATE TABLE shipment_event (
    id UUID NOT NULL PRIMARY KEY,
    shipment_id UUID NOT NULL,
    operator_member_id UUID NOT NULL,
    idempotency_key VARCHAR(36) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    reference VARCHAR(100),
    CONSTRAINT fk_shipment_event_shipment FOREIGN KEY (shipment_id) REFERENCES shipment (id),
    CONSTRAINT fk_shipment_event_operator FOREIGN KEY (operator_member_id) REFERENCES member_account (id),
    CONSTRAINT uq_shipment_event_operator_key UNIQUE (shipment_id, operator_member_id, idempotency_key),
    CONSTRAINT ck_shipment_event_key CHECK (
        idempotency_key ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
    ),
    CONSTRAINT ck_shipment_event_fingerprint CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_shipment_event_status CHECK (status IN ('SHIPPED', 'DELIVERED')),
    CONSTRAINT ck_shipment_event_reference_length CHECK (reference IS NULL OR char_length(reference) <= 100)
);

CREATE INDEX idx_shipment_event_shipment_id ON shipment_event (shipment_id, occurred_at);
CREATE INDEX idx_shipment_event_operator_id ON shipment_event (operator_member_id);

CREATE TABLE return_shipment (
    id UUID NOT NULL PRIMARY KEY,
    return_request_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    instructions VARCHAR(2000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_return_shipment_request FOREIGN KEY (return_request_id)
        REFERENCES order_return_request (id),
    CONSTRAINT uq_return_shipment_request UNIQUE (return_request_id),
    CONSTRAINT ck_return_shipment_status CHECK (
        status IN ('INSTRUCTIONS_ISSUED', 'IN_TRANSIT', 'RECEIVED', 'CLOSED')
    ),
    CONSTRAINT ck_return_shipment_timestamps CHECK (updated_at >= created_at)
);

CREATE TABLE return_shipment_event (
    id UUID NOT NULL PRIMARY KEY,
    return_shipment_id UUID NOT NULL,
    operator_member_id UUID NOT NULL,
    idempotency_key VARCHAR(36) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    reference VARCHAR(100),
    CONSTRAINT fk_return_shipment_event_shipment FOREIGN KEY (return_shipment_id)
        REFERENCES return_shipment (id),
    CONSTRAINT fk_return_shipment_event_operator FOREIGN KEY (operator_member_id)
        REFERENCES member_account (id),
    CONSTRAINT uq_return_shipment_event_operator_key
        UNIQUE (return_shipment_id, operator_member_id, idempotency_key),
    CONSTRAINT ck_return_shipment_event_key CHECK (
        idempotency_key ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
    ),
    CONSTRAINT ck_return_shipment_event_fingerprint CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_return_shipment_event_status CHECK (status IN ('IN_TRANSIT', 'RECEIVED')),
    CONSTRAINT ck_return_shipment_event_reference_length CHECK (
        reference IS NULL OR char_length(reference) <= 100
    )
);

CREATE INDEX idx_return_shipment_event_shipment_id
    ON return_shipment_event (return_shipment_id, occurred_at);
CREATE INDEX idx_return_shipment_event_operator_id
    ON return_shipment_event (operator_member_id);

CREATE TABLE cart_points_adjustment (
    id UUID NOT NULL PRIMARY KEY,
    member_id UUID NOT NULL,
    order_id UUID NOT NULL,
    source_type VARCHAR(32) NOT NULL,
    source_id UUID NOT NULL,
    points BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_cart_points_adjustment_member FOREIGN KEY (member_id) REFERENCES member_account (id),
    CONSTRAINT fk_cart_points_adjustment_order FOREIGN KEY (order_id) REFERENCES customer_order (id),
    CONSTRAINT uq_cart_points_adjustment_source UNIQUE (source_type, source_id),
    CONSTRAINT ck_cart_points_adjustment_source_type CHECK (source_type IN ('CANCELLATION', 'RETURN')),
    CONSTRAINT ck_cart_points_adjustment_points_positive CHECK (points > 0)
);

CREATE INDEX idx_cart_points_adjustment_member_id ON cart_points_adjustment (member_id);
CREATE INDEX idx_cart_points_adjustment_order_id ON cart_points_adjustment (order_id);

INSERT INTO member_authority (code)
VALUES ('shipping:manage')
ON CONFLICT (code) DO NOTHING;

INSERT INTO member_role_authority (role_code, authority_code)
VALUES ('ADMIN', 'shipping:manage')
ON CONFLICT (role_code, authority_code) DO NOTHING;
