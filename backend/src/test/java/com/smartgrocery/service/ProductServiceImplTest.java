package com.smartgrocery.service;

import com.smartgrocery.dto.request.ProductRequest;
import com.smartgrocery.dto.response.ProductResponse;
import com.smartgrocery.entity.Category;
import com.smartgrocery.entity.Product;
import com.smartgrocery.enums.ProductUnit;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.ProductMapper;
import com.smartgrocery.repository.CategoryRepository;
import com.smartgrocery.repository.ProductRepository;
import com.smartgrocery.service.impl.ProductServiceImpl;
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
class ProductServiceImplTest {

    @Mock
    private ProductRepository productRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private AuditLogService auditLogService;

    private ProductServiceImpl productService;

    @BeforeEach
    void setUp() {
        productService = new ProductServiceImpl(
                productRepository,
                categoryRepository,
                new ProductMapper(),
                auditLogService
        );
    }

    @Test
    void createProduct_inheritsCategoryTaxRateAndDefaultThreshold() {
        Category dairy = Category.builder()
                .id(1L)
                .name("Dairy")
                .defaultTaxRate(new BigDecimal("5.00"))
                .active(true)
                .build();

        ProductRequest request = new ProductRequest(
                1L,
                "Amul Gold Milk 1L",
                "Amul",
                "8901262010016",
                "Pasteurized full cream milk",
                ProductUnit.PACK,
                null,
                null,
                null
        );

        when(productRepository.existsByBarcodeIgnoreCase("8901262010016")).thenReturn(false);
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(dairy));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            p.setId(100L);
            p.setCreatedAt(Instant.now());
            p.setUpdatedAt(Instant.now());
            return p;
        });

        ProductResponse response = productService.createProduct(request, 1L);

        assertEquals(100L, response.id());
        assertEquals(new BigDecimal("5.00"), response.taxRate());
        assertEquals(10, response.minStockThreshold());
        assertTrue(response.active());
        verify(auditLogService).record(eq(1L), eq("PRODUCT_CREATED"), eq("Product"), eq(100L), any());
    }

    @Test
    void createProduct_rejectsDuplicateBarcode() {
        ProductRequest request = new ProductRequest(
                1L, "Milk", "Amul", "8901262010016", null, ProductUnit.PACK, null, 5, null
        );
        when(productRepository.existsByBarcodeIgnoreCase("8901262010016")).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> productService.createProduct(request, 1L));
        verify(productRepository, never()).save(any());
    }

    @Test
    void createProduct_rejectsInactiveCategory() {
        Category inactiveCat = Category.builder().id(2L).name("Archived").active(false).build();
        ProductRequest request = new ProductRequest(
                2L, "Old Biscuit", "BrandX", "8900000000011", null, ProductUnit.PACK, null, 10, null
        );

        when(productRepository.existsByBarcodeIgnoreCase("8900000000011")).thenReturn(false);
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(inactiveCat));

        assertThrows(BusinessRuleException.class, () -> productService.createProduct(request, 1L));
        verify(productRepository, never()).save(any());
    }

    @Test
    void getProductByBarcode_returnsProductOrThrows404() {
        Category cat = Category.builder().id(1L).name("Snacks").build();
        Product product = Product.builder()
                .id(7L)
                .category(cat)
                .name("Salted Chips")
                .brand("Lays")
                .barcode("8901491101837")
                .unit(ProductUnit.POUCH)
                .taxRate(new BigDecimal("12.00"))
                .minStockThreshold(15)
                .active(true)
                .build();

        when(productRepository.findByBarcodeWithCategory("8901491101837")).thenReturn(Optional.of(product));
        when(productRepository.findByBarcodeWithCategory("00000000")).thenReturn(Optional.empty());

        ProductResponse found = productService.getProductByBarcode(" 8901491101837 ");
        assertEquals("Salted Chips", found.name());
        assertThrows(ResourceNotFoundException.class, () -> productService.getProductByBarcode("00000000"));
    }

    @Test
    void updateProduct_rejectsBarcodeCollisionWithOtherProduct() {
        Category cat = Category.builder().id(1L).name("Snacks").active(true).build();
        Product existing = Product.builder().id(7L).category(cat).barcode("11111").build();
        ProductRequest request = new ProductRequest(
                1L, "Chips", "Lays", "22222", null, ProductUnit.POUCH, new BigDecimal("12.00"), 10, null
        );

        when(productRepository.findByIdWithCategory(7L)).thenReturn(Optional.of(existing));
        when(productRepository.existsByBarcodeIgnoreCaseAndIdNot("22222", 7L)).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> productService.updateProduct(7L, request, 1L));
    }

    @Test
    void updateProductStatus_deactivatesProductAndAudits() {
        Category cat = Category.builder().id(1L).name("Snacks").active(true).build();
        Product existing = Product.builder()
                .id(7L)
                .category(cat)
                .name("Chips")
                .brand("Lays")
                .barcode("11111")
                .unit(ProductUnit.POUCH)
                .taxRate(new BigDecimal("12.00"))
                .minStockThreshold(10)
                .active(true)
                .build();

        when(productRepository.findByIdWithCategory(7L)).thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponse res = productService.updateProductStatus(7L, false, 1L);

        assertFalse(res.active());
        verify(auditLogService).record(eq(1L), eq("PRODUCT_DEACTIVATED"), eq("Product"), eq(7L), any());
    }
}
