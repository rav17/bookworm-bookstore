package com.bookworm.engagement.writer;

import com.bookworm.catalog.engagement.CatalogEngagementApi;
import com.bookworm.contract.model.WriterSummary;
import com.bookworm.contract.model.WriterSummaryPage;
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
public class WriterFollowService {

    private final FollowedWriterRepository followedWriters;
    private final CatalogEngagementApi catalogue;
    private final Clock clock;

    public WriterFollowService(FollowedWriterRepository followedWriters, CatalogEngagementApi catalogue, Clock clock) {
        this.followedWriters = followedWriters;
        this.catalogue = catalogue;
        this.clock = clock;
    }

    @Transactional
    public void follow(UUID memberId, UUID writerId) {
        if (catalogue.findWriters(List.of(writerId)).isEmpty()) {
            throw new ResourceNotFoundException();
        }
        followedWriters.add(memberId, writerId, clock.instant());
    }

    @Transactional
    public void unfollow(UUID memberId, UUID writerId) {
        followedWriters.remove(memberId, writerId);
    }

    @Transactional(readOnly = true)
    public WriterSummaryPage list(UUID memberId, int page, int size) {
        List<FollowedWriter> entries = followedWriters.findPage(memberId, page, size);
        long totalItems = followedWriters.count(memberId);
        List<UUID> writerIds = entries.stream().map(FollowedWriter::writerId).toList();
        Map<UUID, WriterSummary> availableWriters = catalogue.findWriters(writerIds).stream()
                .collect(Collectors.toMap(WriterSummary::getId, Function.identity()));
        List<WriterSummary> items =
                writerIds.stream().map(availableWriters::get).filter(java.util.Objects::nonNull).toList();
        int total = Math.toIntExact(totalItems);
        int totalPages = (int) ((totalItems + size - 1L) / size);
        return new WriterSummaryPage(
                items,
                page,
                size,
                total,
                totalPages,
                ((long) page + 1) * size < totalItems);
    }
}
