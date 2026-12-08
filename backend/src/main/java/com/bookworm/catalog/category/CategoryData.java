package com.bookworm.catalog.category;

import java.util.UUID;

public record CategoryData(UUID id, String name, String slug, int displayOrder) {}
