package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.CategoryRequest;
import com.smartgrocery.dto.response.CategoryResponse;
import com.smartgrocery.entity.Category;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.CategoryMapper;
import com.smartgrocery.repository.CategoryRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.RoundingMode;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categoryRepository;
    private final CategoryMapper categoryMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public CategoryResponse createCategory(CategoryRequest request, Long actorUserId) {
        String trimmedName = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCase(trimmedName)) {
            throw new DuplicateResourceException("Category already exists: " + trimmedName);
        }

        Category category = new Category();
        category.setName(trimmedName);
        category.setDescription(trimToNull(request.description()));
        category.setDefaultTaxRate(request.defaultTaxRate().setScale(2, RoundingMode.HALF_UP));
        category.setActive(true);

        Category saved = categoryRepository.save(category);
        auditLogService.record(
                actorUserId,
                "CATEGORY_CREATED",
                "Category",
                saved.getId(),
                "Created category " + saved.getName()
        );
        return categoryMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CategoryResponse> listCategories(String search, Boolean active, Pageable pageable) {
        String trimmedSearch = StringUtils.hasText(search) ? search.trim() : null;
        Page<Category> categories;

        if (active != null && trimmedSearch != null) {
            categories = categoryRepository.findByActiveAndNameContainingIgnoreCase(active, trimmedSearch, pageable);
        } else if (active != null) {
            categories = categoryRepository.findByActive(active, pageable);
        } else if (trimmedSearch != null) {
            categories = categoryRepository.findByNameContainingIgnoreCase(trimmedSearch, pageable);
        } else {
            categories = categoryRepository.findAll(pageable);
        }

        return categories.map(categoryMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryResponse getCategoryById(Long id) {
        return categoryMapper.toResponse(requireCategory(id));
    }

    @Override
    @Transactional
    public CategoryResponse updateCategory(Long id, CategoryRequest request, Long actorUserId) {
        Category existing = requireCategory(id);
        String trimmedName = request.name().trim();

        if (categoryRepository.existsByNameIgnoreCaseAndIdNot(trimmedName, id)) {
            throw new DuplicateResourceException("Category already exists: " + trimmedName);
        }

        existing.setName(trimmedName);
        existing.setDescription(trimToNull(request.description()));
        existing.setDefaultTaxRate(request.defaultTaxRate().setScale(2, RoundingMode.HALF_UP));

        Category saved = categoryRepository.save(existing);
        auditLogService.record(
                actorUserId,
                "CATEGORY_UPDATED",
                "Category",
                saved.getId(),
                "Updated category " + saved.getName()
        );
        return categoryMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public CategoryResponse updateCategoryStatus(Long id, boolean active, Long actorUserId) {
        Category existing = requireCategory(id);
        existing.setActive(active);
        Category saved = categoryRepository.save(existing);

        auditLogService.record(
                actorUserId,
                active ? "CATEGORY_ACTIVATED" : "CATEGORY_DEACTIVATED",
                "Category",
                saved.getId(),
                "Changed category active flag to " + active
        );
        return categoryMapper.toResponse(saved);
    }

    private Category requireCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with id: " + id));
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
