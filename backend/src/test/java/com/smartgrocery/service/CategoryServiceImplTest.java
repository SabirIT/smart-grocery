package com.smartgrocery.service;

import com.smartgrocery.dto.request.CategoryRequest;
import com.smartgrocery.dto.response.CategoryResponse;
import com.smartgrocery.entity.Category;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.CategoryMapper;
import com.smartgrocery.repository.CategoryRepository;
import com.smartgrocery.service.impl.CategoryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryServiceImplTest {

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private AuditLogService auditLogService;

    private CategoryServiceImpl categoryService;

    @BeforeEach
    void setUp() {
        categoryService = new CategoryServiceImpl(
                categoryRepository,
                new CategoryMapper(),
                auditLogService
        );
    }

    @Test
    void createCategory_succeedsAndNormalizesTaxScale() {
        CategoryRequest request = new CategoryRequest(
                "  Dairy Products  ",
                "  Packaged milk, butter and paneer  ",
                new BigDecimal("5.5")
        );

        when(categoryRepository.existsByNameIgnoreCase("Dairy Products")).thenReturn(false);
        when(categoryRepository.save(any(Category.class))).thenAnswer(invocation -> {
            Category saved = invocation.getArgument(0);
            saved.setId(1L);
            saved.setCreatedAt(Instant.now());
            return saved;
        });

        CategoryResponse response = categoryService.createCategory(request, 10L);

        assertEquals(1L, response.id());
        assertEquals("Dairy Products", response.name());
        assertEquals("Packaged milk, butter and paneer", response.description());
        assertEquals(new BigDecimal("5.50"), response.defaultTaxRate());
        assertTrue(response.active());
        verify(auditLogService).record(eq(10L), eq("CATEGORY_CREATED"), eq("Category"), eq(1L), any());
    }

    @Test
    void createCategory_throwsDuplicateResourceWhenNameExists() {
        CategoryRequest request = new CategoryRequest("Beverages", "Soft drinks", new BigDecimal("12.00"));
        when(categoryRepository.existsByNameIgnoreCase("Beverages")).thenReturn(true);

        assertThrows(
                DuplicateResourceException.class,
                () -> categoryService.createCategory(request, 10L)
        );
        verify(categoryRepository, never()).save(any());
    }

    @Test
    void updateCategory_succeedsAndRecordsAuditLog() {
        Category existing = Category.builder()
                .id(3L)
                .name("Snacks")
                .description("Packaged chips")
                .defaultTaxRate(new BigDecimal("12.00"))
                .active(true)
                .createdAt(Instant.now())
                .build();

        CategoryRequest request = new CategoryRequest(
                "Savory Snacks",
                "Chips and namkeen",
                new BigDecimal("18.00")
        );

        when(categoryRepository.findById(3L)).thenReturn(Optional.of(existing));
        when(categoryRepository.existsByNameIgnoreCaseAndIdNot("Savory Snacks", 3L)).thenReturn(false);
        when(categoryRepository.save(any(Category.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CategoryResponse response = categoryService.updateCategory(3L, request, 10L);

        assertEquals("Savory Snacks", response.name());
        assertEquals("Chips and namkeen", response.description());
        assertEquals(new BigDecimal("18.00"), response.defaultTaxRate());
        verify(auditLogService).record(eq(10L), eq("CATEGORY_UPDATED"), eq("Category"), eq(3L), any());
    }

    @Test
    void updateCategory_throwsDuplicateResourceWhenAnotherCategoryUsesName() {
        Category existing = Category.builder().id(3L).name("Snacks").build();
        CategoryRequest request = new CategoryRequest("Beverages", null, new BigDecimal("12.00"));

        when(categoryRepository.findById(3L)).thenReturn(Optional.of(existing));
        when(categoryRepository.existsByNameIgnoreCaseAndIdNot("Beverages", 3L)).thenReturn(true);

        assertThrows(
                DuplicateResourceException.class,
                () -> categoryService.updateCategory(3L, request, 10L)
        );
        verify(categoryRepository, never()).save(any());
    }

    @Test
    void getCategoryById_throwsResourceNotFoundWhenMissing() {
        when(categoryRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> categoryService.getCategoryById(99L)
        );
    }

    @Test
    void updateCategoryStatus_deactivatesCategoryAndRecordsAuditLog() {
        Category existing = Category.builder()
                .id(4L)
                .name("Seasonal Items")
                .defaultTaxRate(new BigDecimal("5.00"))
                .active(true)
                .createdAt(Instant.now())
                .build();

        when(categoryRepository.findById(4L)).thenReturn(Optional.of(existing));
        when(categoryRepository.save(any(Category.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CategoryResponse response = categoryService.updateCategoryStatus(4L, false, 10L);

        assertFalse(response.active());
        verify(auditLogService).record(eq(10L), eq("CATEGORY_DEACTIVATED"), eq("Category"), eq(4L), any());
    }
}
