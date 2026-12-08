package com.bookworm.catalog.category;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryReadService {

    private final CategoryRepository categories;

    public CategoryReadService(CategoryRepository categories) {
        this.categories = categories;
    }

    @Transactional(readOnly = true)
    public List<CategoryData> list() {
        return categories.findAllByOrderByDisplayOrderAsc().stream()
                .map(category -> new CategoryData(
                        category.id(), category.name(), category.slug(), category.displayOrder()))
                .toList();
    }
}
