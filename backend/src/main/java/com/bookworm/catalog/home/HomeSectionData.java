package com.bookworm.catalog.home;

import java.util.List;
import java.util.UUID;

public record HomeSectionData(String key, String title, List<UUID> bookIds) {}
