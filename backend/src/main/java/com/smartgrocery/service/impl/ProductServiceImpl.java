package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.ProductRequest;
import com.smartgrocery.dto.response.ProductResponse;
import com.smartgrocery.entity.Category;
import com.smartgrocery.entity.Product;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.ProductMapper;
import com.smartgrocery.repository.CategoryRepository;
import com.smartgrocery.repository.ProductRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.ProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    private static final int DEFAULT_MIN_STOCK = 10;

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductMapper productMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public ProductResponse createProduct(ProductRequest request, Long actorUserId) {
        String barcode = request.barcode().trim();
        if (productRepository.existsByBarcodeIgnoreCase(barcode)) {
            throw new DuplicateResourceException("A product with barcode '" + barcode + "' already exists.");
        }

        Category category = requireActiveCategory(request.categoryId());

        BigDecimal effectiveTax = request.taxRate() != null
                ? request.taxRate().setScale(2, RoundingMode.HALF_UP)
                : category.getDefaultTaxRate();

        int minThreshold = request.minStockThreshold() != null
                ? request.minStockThreshold()
                : DEFAULT_MIN_STOCK;

        Product product = Product.builder()
                .category(category)
                .name(request.name().trim())
                .brand(request.brand().trim())
                .barcode(barcode)
                .description(trimToNull(request.description()))
                .unit(request.unit())
                .taxRate(effectiveTax)
                .minStockThreshold(minThreshold)
                .imagePath(trimToNull(request.imagePath()))
                .active(true)
                .build();

        Product saved = productRepository.save(product);
        auditLogService.record(
                actorUserId,
                "PRODUCT_CREATED",
                "Product",
                saved.getId(),
                "Created product '" + saved.getName() + "' (barcode=" + saved.getBarcode() + ")"
        );
        return productMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductResponse> listProducts(String search, Long categoryId, Boolean active, Pageable pageable) {
        String trimmedSearch = StringUtils.hasText(search) ? search.trim() : null;
        return productRepository.searchProducts(trimmedSearch, categoryId, active, pageable)
                .map(productMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getProductById(Long id) {
        Product product = productRepository.findByIdWithCategory(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));
        return productMapper.toResponse(product);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getProductByBarcode(String barcode) {
        String normalized = barcode != null ? barcode.trim() : "";
        Product product = productRepository.findByBarcodeWithCategory(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found for barcode: " + normalized));
        return productMapper.toResponse(product);
    }

    @Override
    @Transactional
    public ProductResponse updateProduct(Long id, ProductRequest request, Long actorUserId) {
        Product existing = productRepository.findByIdWithCategory(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));

        String barcode = request.barcode().trim();
        if (productRepository.existsByBarcodeIgnoreCaseAndIdNot(barcode, id)) {
            throw new DuplicateResourceException("Another product already uses barcode '" + barcode + "'.");
        }

        Category category = existing.getCategory();
        if (!category.getId().equals(request.categoryId())) {
            category = requireActiveCategory(request.categoryId());
        }

        existing.setCategory(category);
        existing.setName(request.name().trim());
        existing.setBrand(request.brand().trim());
        existing.setBarcode(barcode);
        existing.setDescription(trimToNull(request.description()));
        existing.setUnit(request.unit());
        existing.setTaxRate(request.taxRate() != null
                ? request.taxRate().setScale(2, RoundingMode.HALF_UP)
                : category.getDefaultTaxRate());
        if (request.minStockThreshold() != null) {
            existing.setMinStockThreshold(request.minStockThreshold());
        }
        existing.setImagePath(trimToNull(request.imagePath()));

        Product saved = productRepository.save(existing);
        auditLogService.record(
                actorUserId,
                "PRODUCT_UPDATED",
                "Product",
                saved.getId(),
                "Updated product '" + saved.getName() + "' (barcode=" + saved.getBarcode() + ")"
        );
        return productMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public ProductResponse updateProductStatus(Long id, boolean active, Long actorUserId) {
        Product existing = productRepository.findByIdWithCategory(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));

        existing.setActive(active);
        Product saved = productRepository.save(existing);

        auditLogService.record(
                actorUserId,
                active ? "PRODUCT_ACTIVATED" : "PRODUCT_DEACTIVATED",
                "Product",
                saved.getId(),
                "Updated product active status to " + active
        );
        return productMapper.toResponse(saved);
    }

    private Category requireActiveCategory(Long categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with id: " + categoryId));
        if (!category.isActive()) {
            throw new BusinessRuleException(
                    "INACTIVE_CATEGORY",
                    "Cannot assign product to inactive category '" + category.getName() + "'."
            );
        }
        return category;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
