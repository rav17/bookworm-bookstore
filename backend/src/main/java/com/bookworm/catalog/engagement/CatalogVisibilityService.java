package com.bookworm.catalog.engagement;

import com.bookworm.catalog.access.BookAccessService;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogVisibilityService implements CatalogVisibilityApi {

    private final BookAccessService bookAccess;

    public CatalogVisibilityService(BookAccessService bookAccess) {
        this.bookAccess = bookAccess;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canRead(UUID memberId, UUID bookId) {
        return bookAccess.canRead(bookId, memberId);
    }
}
