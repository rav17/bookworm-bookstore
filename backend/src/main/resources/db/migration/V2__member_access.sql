CREATE TABLE member_account (
    id UUID NOT NULL PRIMARY KEY,
    username VARCHAR(32) NOT NULL,
    contact_email VARCHAR(254),
    password_hash VARCHAR(255) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_member_account_username UNIQUE (username),
    CONSTRAINT ck_member_account_username_canonical CHECK (
        char_length(username) BETWEEN 3 AND 32
        AND username = lower(username)
        AND username ~ '^[a-z0-9][a-z0-9._-]{1,30}[a-z0-9]$'
    ),
    CONSTRAINT ck_member_account_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);

CREATE TABLE member_role (
    code VARCHAR(32) NOT NULL PRIMARY KEY
);

CREATE TABLE member_authority (
    code VARCHAR(64) NOT NULL PRIMARY KEY
);

CREATE TABLE member_role_authority (
    role_code VARCHAR(32) NOT NULL REFERENCES member_role (code),
    authority_code VARCHAR(64) NOT NULL REFERENCES member_authority (code),
    PRIMARY KEY (role_code, authority_code)
);

CREATE TABLE member_account_role (
    member_id UUID NOT NULL REFERENCES member_account (id),
    role_code VARCHAR(32) NOT NULL REFERENCES member_role (code),
    PRIMARY KEY (member_id, role_code)
);

CREATE TABLE member_address (
    id UUID NOT NULL PRIMARY KEY,
    member_id UUID NOT NULL REFERENCES member_account (id),
    recipient_name VARCHAR(120) NOT NULL,
    contact_phone VARCHAR(32) NOT NULL,
    address_line_1 VARCHAR(200) NOT NULL,
    address_line_2 VARCHAR(200),
    locality VARCHAR(120) NOT NULL,
    region VARCHAR(120) NOT NULL,
    postal_code VARCHAR(32) NOT NULL,
    country_code CHAR(2) NOT NULL,
    label VARCHAR(60),
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_member_address_country_code CHECK (country_code ~ '^[A-Z]{2}$')
);

CREATE INDEX idx_member_address_member_id ON member_address (member_id);
CREATE UNIQUE INDEX uq_member_address_default_per_member
    ON member_address (member_id)
    WHERE is_default;

INSERT INTO member_role (code)
VALUES ('CUSTOMER'), ('ADMIN');

INSERT INTO member_authority (code)
VALUES ('member:read'), ('address:manage'), ('member:admin');

INSERT INTO member_role_authority (role_code, authority_code)
VALUES
    ('CUSTOMER', 'member:read'),
    ('CUSTOMER', 'address:manage'),
    ('ADMIN', 'member:read'),
    ('ADMIN', 'address:manage'),
    ('ADMIN', 'member:admin');
