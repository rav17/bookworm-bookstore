package com.bookworm.catalog.publisher;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PublisherRepository extends JpaRepository<Publisher, UUID> {

    List<Publisher> findAllByOrderByNameAsc();
}
