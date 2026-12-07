package com.smartgrocery.service;

import com.smartgrocery.dto.request.CategoryRequest;
import com.smartgrocery.dto.response.CategoryResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CategoryService {

    CategoryResponse createCategory(CategoryRequest request, Long actorUserId);

    Page<CategoryResponse> listCategories(String search, Boolean active, Pageable pageable);

    CategoryResponse getCategoryById(Long id);

    CategoryResponse updateCategory(Long id, CategoryRequest request, Long actorUserId);

    CategoryResponse updateCategoryStatus(Long id, boolean active, Long actorUserId);
}
