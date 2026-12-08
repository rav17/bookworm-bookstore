package com.bookworm.catalog.engagement;

import java.util.UUID;

public interface CatalogVisibilityApi {

    boolean canRead(UUID memberId, UUID bookId);
}
