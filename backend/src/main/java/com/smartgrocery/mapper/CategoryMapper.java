package com.smartgrocery.mapper;

import com.smartgrocery.dto.response.CategoryResponse;
import com.smartgrocery.entity.Category;
import org.springframework.stereotype.Component;

@Component
public class CategoryMapper {

    public CategoryResponse toResponse(Category category) {
        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.getDescription(),
                category.getDefaultTaxRate(),
                category.isActive(),
                category.getCreatedAt()
        );
    }
}
