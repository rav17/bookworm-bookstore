ALTER TABLE book
    ADD COLUMN access_policy VARCHAR(24) NOT NULL DEFAULT 'PUBLIC',
    ADD CONSTRAINT ck_book_access_policy
        CHECK (access_policy IN ('PUBLIC', 'ENTITLEMENT_ONLY'));

CREATE TABLE member_book_access_grant (
    member_id UUID NOT NULL,
    book_id UUID NOT NULL,
    valid_from TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ,
    CONSTRAINT uq_member_book_access_grant_member_book UNIQUE (member_id, book_id),
    CONSTRAINT fk_member_book_access_grant_member FOREIGN KEY (member_id)
        REFERENCES member_account (id),
    CONSTRAINT fk_member_book_access_grant_book FOREIGN KEY (book_id)
        REFERENCES book (id)
);

CREATE INDEX idx_member_book_access_grant_book
    ON member_book_access_grant (book_id, member_id);

CREATE TABLE book_review (
    id UUID NOT NULL PRIMARY KEY,
    member_id UUID NOT NULL,
    book_id UUID NOT NULL,
    rating SMALLINT NOT NULL,
    review_text VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_book_review_member FOREIGN KEY (member_id)
        REFERENCES member_account (id),
    CONSTRAINT fk_book_review_book FOREIGN KEY (book_id)
        REFERENCES book (id),
    CONSTRAINT ck_book_review_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT ck_book_review_text_length CHECK (review_text IS NULL OR char_length(review_text) <= 100),
    CONSTRAINT uq_book_review_member_book UNIQUE (member_id, book_id)
);

CREATE INDEX idx_book_review_book_created
    ON book_review (book_id, created_at DESC, id);

CREATE TABLE wishlist_entry (
    member_id UUID NOT NULL,
    book_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_wishlist_entry PRIMARY KEY (member_id, book_id),
    CONSTRAINT fk_wishlist_entry_member FOREIGN KEY (member_id)
        REFERENCES member_account (id),
    CONSTRAINT fk_wishlist_entry_book FOREIGN KEY (book_id)
        REFERENCES book (id)
);

CREATE INDEX idx_wishlist_entry_book
    ON wishlist_entry (book_id);
CREATE INDEX idx_wishlist_entry_member_created
    ON wishlist_entry (member_id, created_at, book_id);

CREATE TABLE followed_writer (
    member_id UUID NOT NULL,
    author_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_followed_writer PRIMARY KEY (member_id, author_id),
    CONSTRAINT fk_followed_writer_member FOREIGN KEY (member_id)
        REFERENCES member_account (id),
    CONSTRAINT fk_followed_writer_author FOREIGN KEY (author_id)
        REFERENCES author (id)
);

CREATE INDEX idx_followed_writer_author
    ON followed_writer (author_id);
CREATE INDEX idx_followed_writer_member_created
    ON followed_writer (member_id, created_at, author_id);
