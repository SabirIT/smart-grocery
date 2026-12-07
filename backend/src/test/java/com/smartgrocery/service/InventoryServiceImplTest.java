package com.smartgrocery.service;

import com.smartgrocery.dto.request.StockAdjustmentRequest;
import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.dto.response.ProductStockSummaryResponse;
import com.smartgrocery.dto.response.StockMovementResponse;
import com.smartgrocery.dto.response.StoreSettingResponse;
import com.smartgrocery.entity.Category;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.StockMovement;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.ProductUnit;
import com.smartgrocery.enums.StockAdjustmentType;
import com.smartgrocery.enums.StockMovementType;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.mapper.ProductBatchMapper;
import com.smartgrocery.mapper.StockMovementMapper;
import com.smartgrocery.repository.ProductBatchRepository;
import com.smartgrocery.repository.ProductRepository;
import com.smartgrocery.repository.StockMovementRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.impl.InventoryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceImplTest {

    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductBatchRepository productBatchRepository;
    @Mock
    private StockMovementRepository stockMovementRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private StoreSettingService storeSettingService;
    @Mock
    private AuditLogService auditLogService;

    private InventoryServiceImpl inventoryService;

    private Product productLow;
    private Product productHealthy;
    private User adminUser;

    @BeforeEach
    void setUp() {
        inventoryService = new InventoryServiceImpl(
                productRepository,
                productBatchRepository,
                stockMovementRepository,
                userRepository,
                storeSettingService,
                new ProductBatchMapper(),
                new StockMovementMapper(),
                auditLogService
        );

        Category cat = Category.builder().id(1L).name("Dairy").defaultTaxRate(new BigDecimal("5.00")).active(true).build();

        productLow = Product.builder()
                .id(10L)
                .category(cat)
                .name("Butter 100g")
                .brand("Amul")
                .barcode("8901111111111")
                .unit(ProductUnit.PACK)
                .minStockThreshold(10)
                .active(true)
                .build();

        productHealthy = Product.builder()
                .id(11L)
                .category(cat)
                .name("Ghee 500ml")
                .brand("Amul")
                .barcode("8902222222222")
                .unit(ProductUnit.BOTTLE)
                .minStockThreshold(5)
                .active(true)
                .build();

        adminUser = User.builder()
                .id(1L)
                .username("owner")
                .fullName("Owner")
                .email("owner@smartgrocery.local")
                .passwordHash("encoded")
                .active(true)
                .build();
    }

    @Test
    void getLowStockAlerts_ignoresExpiredStockAndSortsAscending() {
        ProductBatch lowSellable = ProductBatch.builder()
                .id(101L)
                .product(productLow)
                .lotNumber("LOT-1")
                .expiryDate(LocalDate.now().plusDays(20))
                .purchaseCost(new BigDecimal("45.00"))
                .availableQuantity(4)
                .active(true)
                .build();

        ProductBatch expiredNotSellable = ProductBatch.builder()
                .id(102L)
                .product(productLow)
                .lotNumber("LOT-OLD")
                .expiryDate(LocalDate.now().minusDays(2))
                .purchaseCost(new BigDecimal("40.00"))
                .availableQuantity(30)
                .active(true)
                .build();

        ProductBatch healthyBatch = ProductBatch.builder()
                .id(103L)
                .product(productHealthy)
                .lotNumber("LOT-G1")
                .expiryDate(LocalDate.now().plusMonths(4))
                .purchaseCost(new BigDecimal("250.00"))
                .availableQuantity(12)
                .active(true)
                .build();

        when(productRepository.findAllActiveWithCategory()).thenReturn(List.of(productLow, productHealthy));
        when(productBatchRepository.findAllActiveWithStock()).thenReturn(List.of(lowSellable, expiredNotSellable, healthyBatch));

        List<ProductStockSummaryResponse> alerts = inventoryService.getLowStockAlerts();

        assertEquals(1, alerts.size());
        assertEquals(10L, alerts.get(0).productId());
        assertEquals(4, alerts.get(0).totalAvailableQuantity());
        assertEquals(30, alerts.get(0).expiredStockQuantity());
        assertTrue(alerts.get(0).lowStock());
        assertEquals(new BigDecimal("180.00"), alerts.get(0).stockValuationAtCost());
    }

    @Test
    void getNearExpiryAlerts_usesConfiguredStoreSettingDaysWhenNull() {
        ProductBatch nearExpiryBatch = ProductBatch.builder()
                .id(201L)
                .product(productLow)
                .lotNumber("LOT-NEAR")
                .expiryDate(LocalDate.now().plusDays(10))
                .mrp(new BigDecimal("60.00"))
                .sellingPrice(new BigDecimal("58.00"))
                .purchaseCost(new BigDecimal("45.00"))
                .receivedQuantity(15)
                .availableQuantity(8)
                .qrToken("qr-near")
                .active(true)
                .build();

        when(storeSettingService.getSettings()).thenReturn(
                new StoreSettingResponse(1L, "Smart Grocery Store", null, null, null, 15, new BigDecimal("5.00"), Instant.now())
        );
        when(productBatchRepository.findNearExpiryBatches(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(nearExpiryBatch));

        List<ProductBatchResponse> alerts = inventoryService.getNearExpiryAlerts(null);

        assertEquals(1, alerts.size());
        assertTrue(alerts.get(0).nearExpiry());
        assertFalse(alerts.get(0).expired());
    }

    @Test
    void adjustStock_expiryWriteOffDecrementsAvailableIncrementsExpiredAndDeactivatesWhenZero() {
        ProductBatch batch = ProductBatch.builder()
                .id(301L)
                .product(productLow)
                .lotNumber("LOT-EXP")
                .expiryDate(LocalDate.now().minusDays(1))
                .availableQuantity(5)
                .expiredQuantity(0)
                .damagedQuantity(0)
                .active(true)
                .build();

        StockAdjustmentRequest request = new StockAdjustmentRequest(
                301L, StockAdjustmentType.EXPIRY_WRITE_OFF, 5, "Expired butter pack write-off"
        );

        when(productBatchRepository.findByIdWithProduct(301L)).thenReturn(Optional.of(batch));
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));
        when(productBatchRepository.save(any(ProductBatch.class))).thenAnswer(inv -> inv.getArgument(0));
        when(stockMovementRepository.save(any(StockMovement.class))).thenAnswer(inv -> {
            StockMovement sm = inv.getArgument(0);
            sm.setId(900L);
            sm.setCreatedAt(Instant.now());
            return sm;
        });

        StockMovementResponse res = inventoryService.adjustStock(request, 1L);

        assertEquals(StockMovementType.EXPIRY_WRITE_OFF, res.movementType());
        assertEquals(-5, res.quantityDelta());
        assertEquals(0, res.balanceAfter());
        assertEquals(5, batch.getExpiredQuantity());
        assertFalse(batch.isActive());
        verify(auditLogService).record(eq(1L), eq("STOCK_ADJUSTED"), eq("ProductBatch"), eq(301L), any());
    }

    @Test
    void adjustStock_rejectsDamageExceedingAvailableStock() {
        ProductBatch batch = ProductBatch.builder()
                .id(302L)
                .product(productLow)
                .lotNumber("LOT-DMG")
                .expiryDate(LocalDate.now().plusDays(15))
                .availableQuantity(3)
                .build();

        StockAdjustmentRequest request = new StockAdjustmentRequest(
                302L, StockAdjustmentType.DAMAGE, 4, "Damaged cartons"
        );

        when(productBatchRepository.findByIdWithProduct(302L)).thenReturn(Optional.of(batch));
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));

        assertThrows(BusinessRuleException.class, () -> inventoryService.adjustStock(request, 1L));
    }

    @Test
    void adjustStock_rejectsPositiveStockInOnExpiredBatch() {
        ProductBatch expiredBatch = ProductBatch.builder()
                .id(303L)
                .product(productLow)
                .lotNumber("LOT-OLD")
                .expiryDate(LocalDate.now().minusDays(3))
                .availableQuantity(0)
                .build();

        StockAdjustmentRequest request = new StockAdjustmentRequest(
                303L, StockAdjustmentType.STOCK_IN, 5, "Recount correction"
        );

        when(productBatchRepository.findByIdWithProduct(303L)).thenReturn(Optional.of(expiredBatch));
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));

        assertThrows(BusinessRuleException.class, () -> inventoryService.adjustStock(request, 1L));
    }
}
