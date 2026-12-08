CREATE TABLE publisher (
    id UUID NOT NULL PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    slug VARCHAR(180) NOT NULL,
    CONSTRAINT uq_publisher_slug UNIQUE (slug)
);

CREATE TABLE author (
    id UUID NOT NULL PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    biography TEXT
);

CREATE TABLE category (
    id UUID NOT NULL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    slug VARCHAR(120) NOT NULL,
    display_order SMALLINT NOT NULL,
    CONSTRAINT uq_category_slug UNIQUE (slug),
    CONSTRAINT uq_category_display_order UNIQUE (display_order),
    CONSTRAINT ck_category_display_order_nonnegative CHECK (display_order >= 0)
);

CREATE TABLE genre (
    id UUID NOT NULL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    CONSTRAINT uq_genre_name UNIQUE (name)
);

CREATE TABLE book (
    id UUID NOT NULL PRIMARY KEY,
    title VARCHAR(250) NOT NULL,
    description TEXT NOT NULL,
    language_code VARCHAR(8) NOT NULL,
    publisher_id UUID NOT NULL REFERENCES publisher (id),
    display_rating NUMERIC(2, 1),
    display_copies_sold BIGINT,
    tentative_delivery_date DATE,
    CONSTRAINT ck_book_display_rating CHECK (display_rating BETWEEN 0 AND 5),
    CONSTRAINT ck_book_display_copies_sold CHECK (display_copies_sold >= 0)
);

CREATE INDEX idx_book_publisher_id ON book (publisher_id);
CREATE INDEX idx_book_language_code ON book (language_code);

CREATE TABLE book_stock (
    book_id UUID NOT NULL PRIMARY KEY REFERENCES book (id),
    available_quantity INTEGER NOT NULL,
    CONSTRAINT ck_book_stock_available_quantity CHECK (available_quantity >= 0)
);

CREATE TABLE book_format (
    id UUID NOT NULL PRIMARY KEY,
    book_id UUID NOT NULL REFERENCES book (id),
    format_code VARCHAR(32) NOT NULL,
    price_amount NUMERIC(10, 2) NOT NULL,
    currency_code CHAR(3) NOT NULL,
    CONSTRAINT uq_book_format_currency UNIQUE (book_id, format_code, currency_code),
    CONSTRAINT ck_book_format_price_nonnegative CHECK (price_amount >= 0),
    CONSTRAINT ck_book_format_currency_code CHECK (currency_code ~ '^[A-Z]{3}$')
);

CREATE INDEX idx_book_format_search ON book_format (format_code, price_amount, book_id);

CREATE TABLE book_author (
    book_id UUID NOT NULL REFERENCES book (id),
    author_id UUID NOT NULL REFERENCES author (id),
    display_order SMALLINT NOT NULL,
    CONSTRAINT pk_book_author PRIMARY KEY (book_id, author_id),
    CONSTRAINT uq_book_author_display_order UNIQUE (book_id, display_order),
    CONSTRAINT ck_book_author_display_order_nonnegative CHECK (display_order >= 0)
);

CREATE INDEX idx_book_author_author_id ON book_author (author_id, book_id);

CREATE TABLE book_category (
    book_id UUID NOT NULL REFERENCES book (id),
    category_id UUID NOT NULL REFERENCES category (id),
    CONSTRAINT pk_book_category PRIMARY KEY (book_id, category_id)
);

CREATE INDEX idx_book_category_category_id ON book_category (category_id, book_id);

CREATE TABLE book_genre (
    book_id UUID NOT NULL REFERENCES book (id),
    genre_id UUID NOT NULL REFERENCES genre (id),
    CONSTRAINT pk_book_genre PRIMARY KEY (book_id, genre_id)
);

CREATE INDEX idx_book_genre_genre_id ON book_genre (genre_id, book_id);

CREATE TABLE related_book (
    book_id UUID NOT NULL REFERENCES book (id),
    related_book_id UUID NOT NULL REFERENCES book (id),
    relation_type VARCHAR(32) NOT NULL,
    display_order SMALLINT NOT NULL,
    CONSTRAINT pk_related_book PRIMARY KEY (book_id, related_book_id),
    CONSTRAINT ck_related_book_not_self CHECK (book_id <> related_book_id),
    CONSTRAINT ck_related_book_display_order_nonnegative CHECK (display_order >= 0)
);

CREATE INDEX idx_related_book_order ON related_book (book_id, display_order);
CREATE INDEX idx_related_book_target_id ON related_book (related_book_id);

CREATE TABLE home_section (
    section_key VARCHAR(32) NOT NULL PRIMARY KEY,
    title VARCHAR(100) NOT NULL,
    display_order SMALLINT NOT NULL,
    CONSTRAINT uq_home_section_display_order UNIQUE (display_order),
    CONSTRAINT ck_home_section_display_order_nonnegative CHECK (display_order >= 0)
);

CREATE TABLE home_section_book (
    section_key VARCHAR(32) NOT NULL REFERENCES home_section (section_key),
    book_id UUID NOT NULL REFERENCES book (id),
    display_order SMALLINT NOT NULL,
    CONSTRAINT pk_home_section_book PRIMARY KEY (section_key, book_id),
    CONSTRAINT uq_home_section_book_display_order UNIQUE (section_key, display_order),
    CONSTRAINT ck_home_section_book_display_order_nonnegative CHECK (display_order >= 0)
);

CREATE INDEX idx_home_section_book_book_id ON home_section_book (book_id);
