ALTER TABLE book_format
    ADD COLUMN delivery_class VARCHAR(16) NOT NULL DEFAULT 'PHYSICAL',
    ADD CONSTRAINT ck_book_format_delivery_class
        CHECK (delivery_class IN ('PHYSICAL', 'DIGITAL'));

UPDATE book_format
SET delivery_class = 'DIGITAL'
WHERE format_code = 'EBOOK';

CREATE TABLE coupon_offer (
    id UUID NOT NULL PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    kind VARCHAR(16) NOT NULL,
    fixed_amount NUMERIC(10, 2),
    percentage NUMERIC(5, 2),
    minimum_subtotal NUMERIC(10, 2),
    maximum_discount NUMERIC(10, 2),
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_coupon_offer_code UNIQUE (code),
    CONSTRAINT ck_coupon_offer_code_canonical CHECK (code = upper(btrim(code))),
    CONSTRAINT ck_coupon_offer_kind CHECK (kind IN ('FIXED', 'PERCENT')),
    CONSTRAINT ck_coupon_offer_kind_value CHECK (
        (kind = 'FIXED' AND fixed_amount IS NOT NULL AND percentage IS NULL)
        OR (kind = 'PERCENT' AND fixed_amount IS NULL AND percentage IS NOT NULL)
    ),
    CONSTRAINT ck_coupon_offer_fixed_amount_nonnegative CHECK (fixed_amount IS NULL OR fixed_amount >= 0),
    CONSTRAINT ck_coupon_offer_percentage_range CHECK (percentage IS NULL OR percentage > 0 AND percentage <= 100),
    CONSTRAINT ck_coupon_offer_minimum_subtotal_nonnegative
        CHECK (minimum_subtotal IS NULL OR minimum_subtotal >= 0),
    CONSTRAINT ck_coupon_offer_maximum_discount_nonnegative
        CHECK (maximum_discount IS NULL OR maximum_discount >= 0),
    CONSTRAINT ck_coupon_offer_validity_window CHECK (ends_at > starts_at)
);

CREATE TABLE cart (
    id UUID NOT NULL PRIMARY KEY,
    member_id UUID NOT NULL,
    coupon_id UUID,
    points_selected BIGINT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_cart_member_account FOREIGN KEY (member_id) REFERENCES member_account (id),
    CONSTRAINT fk_cart_coupon_offer FOREIGN KEY (coupon_id) REFERENCES coupon_offer (id),
    CONSTRAINT uq_cart_member_id UNIQUE (member_id),
    CONSTRAINT ck_cart_points_selected_nonnegative CHECK (points_selected >= 0),
    CONSTRAINT ck_cart_version_nonnegative CHECK (version >= 0)
);

CREATE INDEX idx_cart_coupon_id ON cart (coupon_id);

CREATE TABLE cart_line (
    id UUID NOT NULL PRIMARY KEY,
    cart_id UUID NOT NULL,
    book_format_id UUID NOT NULL,
    quantity BIGINT NOT NULL,
    CONSTRAINT fk_cart_line_cart FOREIGN KEY (cart_id) REFERENCES cart (id) ON DELETE CASCADE,
    CONSTRAINT fk_cart_line_book_format FOREIGN KEY (book_format_id) REFERENCES book_format (id) ON DELETE RESTRICT,
    CONSTRAINT uq_cart_line_cart_format UNIQUE (cart_id, book_format_id),
    CONSTRAINT ck_cart_line_quantity_positive CHECK (quantity > 0)
);

CREATE INDEX idx_cart_line_book_format_id ON cart_line (book_format_id);

CREATE TABLE guest_cart_transfer (
    guest_basket_id UUID NOT NULL PRIMARY KEY,
    member_id UUID NOT NULL,
    transferred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_guest_cart_transfer_member FOREIGN KEY (member_id) REFERENCES member_account (id)
);

CREATE INDEX idx_guest_cart_transfer_member_id ON guest_cart_transfer (member_id);

CREATE TABLE coupon_redemption (
    coupon_id UUID NOT NULL,
    member_id UUID NOT NULL,
    redeemed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_coupon_redemption_offer FOREIGN KEY (coupon_id) REFERENCES coupon_offer (id),
    CONSTRAINT fk_coupon_redemption_member FOREIGN KEY (member_id) REFERENCES member_account (id),
    CONSTRAINT pk_coupon_redemption PRIMARY KEY (coupon_id, member_id)
);

CREATE INDEX idx_coupon_redemption_member_id ON coupon_redemption (member_id);

CREATE TABLE gift_points_balance (
    member_id UUID NOT NULL PRIMARY KEY,
    available_points BIGINT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_gift_points_balance_member FOREIGN KEY (member_id) REFERENCES member_account (id),
    CONSTRAINT ck_gift_points_balance_nonnegative CHECK (available_points >= 0),
    CONSTRAINT ck_gift_points_balance_version_nonnegative CHECK (version >= 0)
);
