package com.smartgrocery.service;

import com.smartgrocery.dto.request.PurchaseItemRequest;
import com.smartgrocery.dto.request.PurchaseRequest;
import com.smartgrocery.dto.response.PurchaseResponse;
import com.smartgrocery.entity.Category;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.Purchase;
import com.smartgrocery.entity.PurchaseItem;
import com.smartgrocery.entity.StockMovement;
import com.smartgrocery.entity.Supplier;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.ProductUnit;
import com.smartgrocery.enums.PurchaseStatus;
import com.smartgrocery.enums.StockMovementType;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.mapper.PurchaseMapper;
import com.smartgrocery.repository.ProductBatchRepository;
import com.smartgrocery.repository.ProductRepository;
import com.smartgrocery.repository.PurchaseRepository;
import com.smartgrocery.repository.StockMovementRepository;
import com.smartgrocery.repository.SupplierRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.impl.PurchaseServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseServiceImplTest {

    @Mock
    private PurchaseRepository purchaseRepository;
    @Mock
    private SupplierRepository supplierRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductBatchRepository productBatchRepository;
    @Mock
    private StockMovementRepository stockMovementRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AuditLogService auditLogService;

    private PurchaseServiceImpl purchaseService;

    private Supplier activeSupplier;
    private User adminUser;
    private Product activeProduct;

    @BeforeEach
    void setUp() {
        purchaseService = new PurchaseServiceImpl(
                purchaseRepository,
                supplierRepository,
                productRepository,
                productBatchRepository,
                stockMovementRepository,
                userRepository,
                new PurchaseMapper(),
                auditLogService
        );

        activeSupplier = Supplier.builder()
                .id(1L)
                .name("Metro Wholesale")
                .contactNumber("9876543210")
                .active(true)
                .build();

        adminUser = User.builder()
                .id(10L)
                .username("owner")
                .fullName("Store Owner")
                .email("owner@smartgrocery.local")
                .passwordHash("encoded")
                .active(true)
                .build();

        Category category = Category.builder()
                .id(2L)
                .name("Beverages")
                .defaultTaxRate(new BigDecimal("12.00"))
                .active(true)
                .build();

        activeProduct = Product.builder()
                .id(5L)
                .category(category)
                .name("Green Tea 100g")
                .brand("Tata")
                .barcode("8901234567890")
                .unit(ProductUnit.PACK)
                .taxRate(new BigDecimal("12.00"))
                .active(true)
                .build();
    }

    @Test
    void createPurchase_confirmedCreatesBatchComputesTotalAndLogsStockMovement() {
        LocalDate expiry = LocalDate.now().plusMonths(8);
        PurchaseItemRequest itemReq = new PurchaseItemRequest(
                null,
                5L,
                "LOT-TEA-01",
                LocalDate.now().minusDays(10),
                expiry,
                new BigDecimal("150.00"),
                new BigDecimal("140.00"),
                20,
                new BigDecimal("110.50")
        );
        PurchaseRequest request = new PurchaseRequest(
                1L,
                "INV-2026-01",
                LocalDate.now(),
                "Morning delivery",
                true,
                List.of(itemReq)
        );

        when(supplierRepository.findById(1L)).thenReturn(Optional.of(activeSupplier));
        when(userRepository.findById(10L)).thenReturn(Optional.of(adminUser));
        when(productRepository.findByIdWithCategory(5L)).thenReturn(Optional.of(activeProduct));
        when(productBatchRepository.existsByProductIdAndLotNumberIgnoreCaseAndExpiryDate(5L, "LOT-TEA-01", expiry))
                .thenReturn(false);
        when(productBatchRepository.save(any(ProductBatch.class))).thenAnswer(inv -> {
            ProductBatch b = inv.getArgument(0);
            b.setId(77L);
            return b;
        });
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(inv -> {
            Purchase p = inv.getArgument(0);
            p.setId(500L);
            p.setCreatedAt(Instant.now());
            p.getItems().forEach(i -> i.setId(900L));
            return p;
        });

        PurchaseResponse response = purchaseService.createPurchase(request, 10L);

        assertEquals(500L, response.id());
        assertEquals(PurchaseStatus.CONFIRMED, response.status());
        assertEquals(new BigDecimal("2210.00"), response.totalAmount());
        assertEquals(1, response.items().size());
        assertEquals(77L, response.items().get(0).productBatchId());

        ArgumentCaptor<StockMovement> smCaptor = ArgumentCaptor.forClass(StockMovement.class);
        verify(stockMovementRepository).save(smCaptor.capture());
        assertEquals(StockMovementType.PURCHASE, smCaptor.getValue().getMovementType());
        assertEquals(20, smCaptor.getValue().getQuantityDelta());
        assertEquals(20, smCaptor.getValue().getBalanceAfter());
        assertEquals(500L, smCaptor.getValue().getReferenceId());
        verify(auditLogService).record(eq(10L), eq("PURCHASE_CONFIRMED"), eq("Purchase"), eq(500L), any());
    }

    @Test
    void createPurchase_existingBatchReplenishesStockAndUpdatesCost() {
        ProductBatch existingBatch = ProductBatch.builder()
                .id(77L)
                .product(activeProduct)
                .lotNumber("LOT-TEA-01")
                .expiryDate(LocalDate.now().plusMonths(6))
                .mrp(new BigDecimal("150.00"))
                .sellingPrice(new BigDecimal("140.00"))
                .purchaseCost(new BigDecimal("105.00"))
                .receivedQuantity(10)
                .availableQuantity(4)
                .active(true)
                .build();

        PurchaseItemRequest itemReq = new PurchaseItemRequest(
                77L, null, null, null, null, null, null, 15, new BigDecimal("108.00")
        );
        PurchaseRequest request = new PurchaseRequest(
                1L, "INV-99", LocalDate.now(), null, true, List.of(itemReq)
        );

        when(supplierRepository.findById(1L)).thenReturn(Optional.of(activeSupplier));
        when(userRepository.findById(10L)).thenReturn(Optional.of(adminUser));
        when(productBatchRepository.findByIdWithProduct(77L)).thenReturn(Optional.of(existingBatch));
        when(productBatchRepository.save(any(ProductBatch.class))).thenAnswer(inv -> inv.getArgument(0));
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(inv -> {
            Purchase p = inv.getArgument(0);
            p.setId(501L);
            return p;
        });

        PurchaseResponse response = purchaseService.createPurchase(request, 10L);

        assertEquals(25, existingBatch.getReceivedQuantity());
        assertEquals(19, existingBatch.getAvailableQuantity());
        assertEquals(new BigDecimal("108.00"), existingBatch.getPurchaseCost());
        assertEquals(new BigDecimal("1620.00"), response.totalAmount());
    }

    @Test
    void createPurchase_draftDoesNotRecordStockMovementUntilConfirmed() {
        LocalDate expiry = LocalDate.now().plusMonths(8);
        PurchaseItemRequest itemReq = new PurchaseItemRequest(
                null, 5L, "LOT-DRAFT-1", null, expiry,
                new BigDecimal("100.00"), new BigDecimal("95.00"), 12, new BigDecimal("80.00")
        );
        PurchaseRequest request = new PurchaseRequest(
                1L, "INV-DRAFT", LocalDate.now(), "Awaiting delivery", false, List.of(itemReq)
        );

        when(supplierRepository.findById(1L)).thenReturn(Optional.of(activeSupplier));
        when(userRepository.findById(10L)).thenReturn(Optional.of(adminUser));
        when(productRepository.findByIdWithCategory(5L)).thenReturn(Optional.of(activeProduct));
        when(productBatchRepository.existsByProductIdAndLotNumberIgnoreCaseAndExpiryDate(5L, "LOT-DRAFT-1", expiry))
                .thenReturn(false);
        when(productBatchRepository.save(any(ProductBatch.class))).thenAnswer(inv -> {
            ProductBatch b = inv.getArgument(0);
            b.setId(88L);
            return b;
        });
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(inv -> {
            Purchase p = inv.getArgument(0);
            p.setId(502L);
            return p;
        });

        PurchaseResponse response = purchaseService.createPurchase(request, 10L);

        assertEquals(PurchaseStatus.DRAFT, response.status());
        verify(stockMovementRepository, never()).save(any());
        verify(auditLogService).record(eq(10L), eq("PURCHASE_DRAFT_CREATED"), eq("Purchase"), eq(502L), any());
    }

    @Test
    void createPurchase_rejectsInactiveSupplier() {
        activeSupplier.setActive(false);
        PurchaseItemRequest itemReq = new PurchaseItemRequest(
                77L, null, null, null, null, null, null, 5, new BigDecimal("50.00")
        );
        PurchaseRequest request = new PurchaseRequest(
                1L, null, LocalDate.now(), null, true, List.of(itemReq)
        );

        when(supplierRepository.findById(1L)).thenReturn(Optional.of(activeSupplier));

        assertThrows(BusinessRuleException.class, () -> purchaseService.createPurchase(request, 10L));
        verify(purchaseRepository, never()).save(any());
    }

    @Test
    void confirmPurchase_activatesFreshDraftBatchAndLogsStockMovement() {
        ProductBatch draftBatch = ProductBatch.builder()
                .id(88L)
                .product(activeProduct)
                .lotNumber("LOT-DRAFT-1")
                .expiryDate(LocalDate.now().plusMonths(6))
                .mrp(new BigDecimal("100.00"))
                .sellingPrice(new BigDecimal("95.00"))
                .purchaseCost(new BigDecimal("80.00"))
                .receivedQuantity(12)
                .availableQuantity(0)
                .active(false)
                .build();

        Purchase draftPurchase = Purchase.builder()
                .id(502L)
                .purchaseNumber("PUR-20261203-DRAFT001")
                .supplier(activeSupplier)
                .purchaseDate(LocalDate.now())
                .totalAmount(new BigDecimal("960.00"))
                .status(PurchaseStatus.DRAFT)
                .createdBy(adminUser)
                .build();
        draftPurchase.addItem(PurchaseItem.builder()
                .id(1L)
                .productBatch(draftBatch)
                .quantity(12)
                .unitCost(new BigDecimal("80.00"))
                .lineTotal(new BigDecimal("960.00"))
                .build());

        when(purchaseRepository.findByIdWithDetails(502L)).thenReturn(Optional.of(draftPurchase));
        when(userRepository.findById(10L)).thenReturn(Optional.of(adminUser));
        when(stockMovementRepository.countByProductBatchId(88L)).thenReturn(0L);
        when(productBatchRepository.save(any(ProductBatch.class))).thenAnswer(inv -> inv.getArgument(0));
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(inv -> inv.getArgument(0));

        PurchaseResponse res = purchaseService.confirmPurchase(502L, 10L);

        assertEquals(PurchaseStatus.CONFIRMED, res.status());
        assertTrue(draftBatch.isActive());
        assertEquals(12, draftBatch.getReceivedQuantity());
        assertEquals(12, draftBatch.getAvailableQuantity());
        verify(stockMovementRepository).save(any(StockMovement.class));
        verify(auditLogService).record(eq(10L), eq("PURCHASE_CONFIRMED"), eq("Purchase"), eq(502L), any());
    }

    @Test
    void cancelPurchase_confirmedReversesStockAndLogsAdjustment() {
        ProductBatch batch = ProductBatch.builder()
                .id(77L)
                .product(activeProduct)
                .lotNumber("LOT-1")
                .expiryDate(LocalDate.now().plusMonths(6))
                .mrp(new BigDecimal("100.00"))
                .sellingPrice(new BigDecimal("95.00"))
                .purchaseCost(new BigDecimal("80.00"))
                .receivedQuantity(10)
                .availableQuantity(10)
                .active(true)
                .build();

        Purchase purchase = Purchase.builder()
                .id(600L)
                .purchaseNumber("PUR-20261203-0001")
                .supplier(activeSupplier)
                .purchaseDate(LocalDate.now())
                .totalAmount(new BigDecimal("800.00"))
                .status(PurchaseStatus.CONFIRMED)
                .createdBy(adminUser)
                .build();
        purchase.addItem(PurchaseItem.builder()
                .id(1L)
                .productBatch(batch)
                .quantity(10)
                .unitCost(new BigDecimal("80.00"))
                .lineTotal(new BigDecimal("800.00"))
                .build());

        when(purchaseRepository.findByIdWithDetails(600L)).thenReturn(Optional.of(purchase));
        when(userRepository.findById(10L)).thenReturn(Optional.of(adminUser));
        when(productBatchRepository.save(any(ProductBatch.class))).thenAnswer(inv -> inv.getArgument(0));
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(inv -> inv.getArgument(0));

        PurchaseResponse res = purchaseService.cancelPurchase(600L, 10L);

        assertEquals(PurchaseStatus.CANCELLED, res.status());
        assertEquals(0, batch.getAvailableQuantity());
        assertFalse(batch.isActive());

        ArgumentCaptor<StockMovement> smCaptor = ArgumentCaptor.forClass(StockMovement.class);
        verify(stockMovementRepository).save(smCaptor.capture());
        assertEquals(StockMovementType.ADJUSTMENT, smCaptor.getValue().getMovementType());
        assertEquals(-10, smCaptor.getValue().getQuantityDelta());
        assertEquals(0, smCaptor.getValue().getBalanceAfter());
    }

    @Test
    void cancelPurchase_rejectsWhenStockAlreadyConsumed() {
        ProductBatch batch = ProductBatch.builder()
                .id(77L)
                .product(activeProduct)
                .lotNumber("LOT-1")
                .expiryDate(LocalDate.now().plusMonths(6))
                .receivedQuantity(10)
                .availableQuantity(4)
                .active(true)
                .build();

        Purchase purchase = Purchase.builder()
                .id(600L)
                .purchaseNumber("PUR-20261203-0001")
                .supplier(activeSupplier)
                .purchaseDate(LocalDate.now())
                .totalAmount(new BigDecimal("800.00"))
                .status(PurchaseStatus.CONFIRMED)
                .createdBy(adminUser)
                .build();
        purchase.addItem(PurchaseItem.builder()
                .id(1L)
                .productBatch(batch)
                .quantity(10)
                .unitCost(new BigDecimal("80.00"))
                .lineTotal(new BigDecimal("800.00"))
                .build());

        when(purchaseRepository.findByIdWithDetails(600L)).thenReturn(Optional.of(purchase));
        when(userRepository.findById(10L)).thenReturn(Optional.of(adminUser));

        assertThrows(BusinessRuleException.class, () -> purchaseService.cancelPurchase(600L, 10L));
        verify(stockMovementRepository, never()).save(any());
    }
}
