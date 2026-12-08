package com.bookworm.engagement.wishlist;

import com.bookworm.catalog.engagement.CatalogEngagementApi;
import com.bookworm.contract.model.BookPage;
import com.bookworm.contract.model.BookSummary;
import com.bookworm.platform.error.ResourceNotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WishlistService {

    private final WishlistRepository wishlist;
    private final CatalogEngagementApi catalogue;
    private final Clock clock;

    public WishlistService(WishlistRepository wishlist, CatalogEngagementApi catalogue, Clock clock) {
        this.wishlist = wishlist;
        this.catalogue = catalogue;
        this.clock = clock;
    }

    @Transactional
    public void add(UUID memberId, UUID bookId) {
        if (catalogue.findVisibleBooks(memberId, List.of(bookId)).isEmpty()) {
            throw new ResourceNotFoundException();
        }
        wishlist.add(memberId, bookId, clock.instant());
    }

    @Transactional
    public void remove(UUID memberId, UUID bookId) {
        wishlist.remove(memberId, bookId);
    }

    @Transactional(readOnly = true)
    public BookPage list(UUID memberId, int page, int size) {
        List<WishlistEntry> entries = wishlist.findPage(memberId, page, size);
        long totalItems = wishlist.count(memberId);
        List<UUID> bookIds = entries.stream().map(WishlistEntry::bookId).toList();
        Map<UUID, BookSummary> visibleBooks = catalogue.findVisibleBooks(memberId, bookIds).stream()
                .collect(Collectors.toMap(BookSummary::getId, Function.identity()));
        List<BookSummary> items = bookIds.stream().map(visibleBooks::get).filter(java.util.Objects::nonNull).toList();
        int total = Math.toIntExact(totalItems);
        int totalPages = (int) ((totalItems + size - 1L) / size);
        return new BookPage(
                items,
                page,
                size,
                total,
                totalPages,
                ((long) page + 1) * size < totalItems);
    }
}
