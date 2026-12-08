package com.bookworm.catalog.home;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "home_section")
public class HomeSection {

    @Id
    @Column(name = "section_key", nullable = false, length = 32)
    private String sectionKey;

    @Column(name = "title", nullable = false, length = 100)
    private String title;

    @Column(name = "display_order", nullable = false, unique = true)
    private short displayOrder;

    protected HomeSection() {}

    public String sectionKey() {
        return sectionKey;
    }

    public String title() {
        return title;
    }

    public short displayOrder() {
        return displayOrder;
    }
}
