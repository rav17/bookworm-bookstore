package com.bookworm.catalog.access;

public final class BookAccessSql {

    public static final String VISIBLE_BOOK_PREDICATE = """
            (b.access_policy = 'PUBLIC' OR EXISTS (
                SELECT 1
                FROM member_book_access_grant access_grant
                WHERE access_grant.book_id = b.id
                  AND access_grant.member_id = :memberId
                  AND access_grant.valid_from <= :evaluatedAt
                  AND (access_grant.expires_at IS NULL OR :evaluatedAt < access_grant.expires_at)
            ))
            """;

    private BookAccessSql() {}
}
