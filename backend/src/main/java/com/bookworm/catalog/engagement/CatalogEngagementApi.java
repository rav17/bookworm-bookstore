package com.bookworm.catalog.engagement;

import com.bookworm.contract.model.BookSummary;
import com.bookworm.contract.model.WriterSummary;
import java.util.List;
import java.util.UUID;

public interface CatalogEngagementApi {

    List<BookSummary> findVisibleBooks(UUID memberId, List<UUID> bookIds);

    List<WriterSummary> findWriters(List<UUID> writerIds);
}
