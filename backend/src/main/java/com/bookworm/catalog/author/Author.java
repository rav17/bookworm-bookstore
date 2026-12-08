package com.bookworm.catalog.author;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "author")
public class Author {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "biography", columnDefinition = "text")
    private String biography;

    protected Author() {}

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String biography() {
        return biography;
    }
}
