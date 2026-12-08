CREATE TABLE customer_order (
    id UUID NOT NULL PRIMARY KEY,
    member_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    placed_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    confirmed_at TIMESTAMPTZ,
    subtotal NUMERIC(38, 2) NOT NULL,
    tax NUMERIC(38, 2) NOT NULL,
    delivery NUMERIC(38, 2) NOT NULL,
    coupon_discount NUMERIC(38, 2) NOT NULL,
    points_value NUMERIC(38, 2) NOT NULL,
    payable NUMERIC(38, 2) NOT NULL,
    currency_code CHAR(3) NOT NULL,
    coupon_id UUID,
    points_used BIGINT NOT NULL DEFAULT 0,
    delivery_address_id UUID,
    recipient_name VARCHAR(120),
    contact_phone VARCHAR(32),
    address_line_1 VARCHAR(200),
    address_line_2 VARCHAR(200),
    locality VARCHAR(120),
    region VARCHAR(120),
    postal_code VARCHAR(32),
    country_code CHAR(2),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_customer_order_member FOREIGN KEY (member_id) REFERENCES member_account (id),
    CONSTRAINT fk_customer_order_coupon FOREIGN KEY (coupon_id) REFERENCES coupon_offer (id),
    CONSTRAINT ck_customer_order_status CHECK (status IN ('PENDING_PAYMENT', 'CONFIRMED', 'EXPIRED')),
    CONSTRAINT ck_customer_order_expiry CHECK (expires_at = placed_at + INTERVAL '15 minutes'),
    CONSTRAINT ck_customer_order_confirmation CHECK (
        (status = 'CONFIRMED' AND confirmed_at IS NOT NULL
            AND confirmed_at >= placed_at AND confirmed_at < expires_at)
        OR (status <> 'CONFIRMED' AND confirmed_at IS NULL)
    ),
    CONSTRAINT ck_customer_order_money_nonnegative CHECK (
        subtotal >= 0 AND tax >= 0 AND delivery >= 0 AND coupon_discount >= 0
        AND points_value >= 0 AND payable >= 0
    ),
    CONSTRAINT ck_customer_order_amounts_consistent CHECK (
        coupon_discount <= subtotal
        AND points_value = points_used
        AND payable = subtotal + tax + delivery - coupon_discount - points_value
    ),
    CONSTRAINT ck_customer_order_currency CHECK (currency_code = 'INR'),
    CONSTRAINT ck_customer_order_points_nonnegative CHECK (points_used >= 0),
    CONSTRAINT ck_customer_order_version_nonnegative CHECK (version >= 0),
    CONSTRAINT ck_customer_order_address_snapshot CHECK (
        (delivery_address_id IS NULL AND recipient_name IS NULL AND contact_phone IS NULL
            AND address_line_1 IS NULL AND address_line_2 IS NULL AND locality IS NULL
            AND region IS NULL AND postal_code IS NULL AND country_code IS NULL)
        OR (delivery_address_id IS NOT NULL AND recipient_name IS NOT NULL AND contact_phone IS NOT NULL
            AND address_line_1 IS NOT NULL AND locality IS NOT NULL AND region IS NOT NULL
            AND postal_code IS NOT NULL AND country_code ~ '^[A-Z]{2}$')
    )
);

CREATE INDEX idx_customer_order_member_placed
    ON customer_order (member_id, placed_at DESC, id DESC);
CREATE INDEX idx_customer_order_status_expiry
    ON customer_order (status, expires_at);
CREATE INDEX idx_customer_order_coupon_id ON customer_order (coupon_id);

CREATE TABLE order_line (
    id UUID NOT NULL PRIMARY KEY,
    order_id UUID NOT NULL,
    book_id UUID NOT NULL,
    book_format_id UUID NOT NULL,
    title VARCHAR(250) NOT NULL,
    format_code VARCHAR(32) NOT NULL,
    delivery_class VARCHAR(16) NOT NULL,
    quantity BIGINT NOT NULL,
    unit_price NUMERIC(10, 2) NOT NULL,
    line_total NUMERIC(38, 2) NOT NULL,
    CONSTRAINT fk_order_line_order FOREIGN KEY (order_id) REFERENCES customer_order (id),
    CONSTRAINT ck_order_line_delivery_class CHECK (delivery_class IN ('PHYSICAL', 'DIGITAL')),
    CONSTRAINT ck_order_line_quantity_positive CHECK (quantity > 0),
    CONSTRAINT ck_order_line_money_nonnegative CHECK (unit_price >= 0 AND line_total >= 0),
    CONSTRAINT ck_order_line_total CHECK (line_total = unit_price * quantity),
    CONSTRAINT uq_order_line_order_format UNIQUE (order_id, book_format_id)
);

CREATE INDEX idx_order_line_order_id ON order_line (order_id);

CREATE TABLE order_status_history (
    id UUID NOT NULL PRIMARY KEY,
    order_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_order_status_history_order FOREIGN KEY (order_id) REFERENCES customer_order (id),
    CONSTRAINT ck_order_status_history_status CHECK (status IN ('PENDING_PAYMENT', 'CONFIRMED', 'EXPIRED')),
    CONSTRAINT uq_order_status_history_order_status UNIQUE (order_id, status)
);

CREATE INDEX idx_order_status_history_order_id ON order_status_history (order_id, changed_at);

CREATE TABLE order_submission (
    id UUID NOT NULL PRIMARY KEY,
    member_id UUID NOT NULL,
    operation VARCHAR(32) NOT NULL,
    idempotency_key VARCHAR(36) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    order_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_order_submission_member FOREIGN KEY (member_id) REFERENCES member_account (id),
    CONSTRAINT fk_order_submission_order FOREIGN KEY (order_id) REFERENCES customer_order (id)
        DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT ck_order_submission_operation CHECK (operation = 'PLACE_ORDER'),
    CONSTRAINT ck_order_submission_key CHECK (
        idempotency_key ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
    ),
    CONSTRAINT ck_order_submission_fingerprint CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    CONSTRAINT uq_order_submission_member_operation_key UNIQUE (member_id, operation, idempotency_key),
    CONSTRAINT uq_order_submission_order UNIQUE (order_id)
);

CREATE TABLE cart_buy_again_submission (
    id UUID NOT NULL PRIMARY KEY,
    member_id UUID NOT NULL,
    operation VARCHAR(32) NOT NULL,
    idempotency_key VARCHAR(36) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_cart_buy_again_submission_member FOREIGN KEY (member_id) REFERENCES member_account (id),
    CONSTRAINT ck_cart_buy_again_operation CHECK (operation = 'BUY_AGAIN'),
    CONSTRAINT ck_cart_buy_again_key CHECK (
        idempotency_key ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
    ),
    CONSTRAINT ck_cart_buy_again_fingerprint CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    CONSTRAINT uq_cart_buy_again_member_operation_key UNIQUE (member_id, operation, idempotency_key)
);

ALTER TABLE coupon_redemption
    ADD COLUMN order_id UUID,
    ADD CONSTRAINT fk_coupon_redemption_order FOREIGN KEY (order_id) REFERENCES customer_order (id);

CREATE INDEX idx_coupon_redemption_order_id ON coupon_redemption (order_id);
