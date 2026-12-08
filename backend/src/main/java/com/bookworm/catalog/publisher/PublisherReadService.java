package com.bookworm.catalog.publisher;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublisherReadService {

    private final PublisherRepository publishers;

    public PublisherReadService(PublisherRepository publishers) {
        this.publishers = publishers;
    }

    @Transactional(readOnly = true)
    public List<PublisherData> list() {
        return publishers.findAllByOrderByNameAsc().stream()
                .map(publisher -> new PublisherData(publisher.id(), publisher.name()))
                .toList();
    }
}
