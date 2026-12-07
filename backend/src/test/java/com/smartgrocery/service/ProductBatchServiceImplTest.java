package com.smartgrocery.service;

import com.smartgrocery.dto.request.ProductBatchRequest;
import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.entity.Category;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.StockMovement;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.ProductUnit;
import com.smartgrocery.enums.StockMovementType;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.ProductBatchMapper;
import com.smartgrocery.repository.ProductBatchRepository;
import com.smartgrocery.repository.ProductRepository;
import com.smartgrocery.repository.StockMovementRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.impl.ProductBatchServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductBatchServiceImplTest {

    @Mock
    private ProductBatchRepository productBatchRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private StockMovementRepository stockMovementRepository;
    @Mock
    private AuditLogService auditLogService;

    private ProductBatchServiceImpl batchService;

    @BeforeEach
    void setUp() {
        batchService = new ProductBatchServiceImpl(
                productBatchRepository,
                productRepository,
                userRepository,
                stockMovementRepository,
                new ProductBatchMapper(),
                auditLogService
        );
    }

    @Test
    void createBatch_defaultsSellingPriceToMrpGeneratesQrAndWritesLedger() {
        Product product = activeProduct(1L);
        User actor = User.builder().id(10L).username("staff1").build();
        LocalDate mfg = LocalDate.now().minusDays(5);
        LocalDate exp = LocalDate.now().plusDays(60);

        ProductBatchRequest request = new ProductBatchRequest(
                1L, "LOT-2026-A", mfg, exp, new BigDecimal("65.00"), null,
                new BigDecimal("52.00"), 50, "Morning delivery"
        );

        when(productRepository.findByIdWithCategory(1L)).thenReturn(Optional.of(product));
        when(productBatchRepository.existsByProductIdAndLotNumberIgnoreCaseAndExpiryDate(1L, "LOT-2026-A", exp))
                .thenReturn(false);
        when(userRepository.findById(10L)).thenReturn(Optional.of(actor));
        when(productBatchRepository.save(any(ProductBatch.class))).thenAnswer(inv -> {
            ProductBatch b = inv.getArgument(0);
            b.setId(200L);
            b.setCreatedAt(Instant.now());
            return b;
        });

        ProductBatchResponse response = batchService.createBatch(request, 10L);

        assertEquals(200L, response.id());
        assertEquals(new BigDecimal("65.00"), response.sellingPrice());
        assertEquals(50, response.availableQuantity());
        assertNotNull(response.qrToken());
        assertFalse(response.expired());
        assertFalse(response.nearExpiry());

        ArgumentCaptor<StockMovement> ledgerCaptor = ArgumentCaptor.forClass(StockMovement.class);
        verify(stockMovementRepository).save(ledgerCaptor.capture());
        assertEquals(StockMovementType.PURCHASE, ledgerCaptor.getValue().getMovementType());
        assertEquals(50, ledgerCaptor.getValue().getQuantityDelta());
        assertEquals(50, ledgerCaptor.getValue().getBalanceAfter());
        verify(auditLogService).record(eq(10L), eq("BATCH_CREATED"), eq("ProductBatch"), eq(200L), any());
    }

    @Test
    void createBatch_rejectsExpiredDate() {
        when(productRepository.findByIdWithCategory(1L)).thenReturn(Optional.of(activeProduct(1L)));

        ProductBatchRequest request = new ProductBatchRequest(
                1L, "LOT-OLD", null, LocalDate.now(), new BigDecimal("50.00"), null,
                new BigDecimal("40.00"), 10, null
        );

        assertThrows(BusinessRuleException.class, () -> batchService.createBatch(request, 10L));
        verify(productBatchRepository, never()).save(any());
    }

    @Test
    void createBatch_rejectsManufacturingDateAfterExpiry() {
        when(productRepository.findByIdWithCategory(1L)).thenReturn(Optional.of(activeProduct(1L)));

        LocalDate exp = LocalDate.now().plusDays(15);
        ProductBatchRequest request = new ProductBatchRequest(
                1L, "LOT-BAD-DATE", exp.plusDays(1), exp, new BigDecimal("50.00"), null,
                new BigDecimal("40.00"), 10, null
        );

        assertThrows(BusinessRuleException.class, () -> batchService.createBatch(request, 10L));
    }

    @Test
    void createBatch_rejectsSellingPriceAboveMrp() {
        when(productRepository.findByIdWithCategory(1L)).thenReturn(Optional.of(activeProduct(1L)));

        ProductBatchRequest request = new ProductBatchRequest(
                1L, "LOT-PRICE", null, LocalDate.now().plusDays(30),
                new BigDecimal("50.00"), new BigDecimal("55.00"), new BigDecimal("40.00"), 10, null
        );

        assertThrows(BusinessRuleException.class, () -> batchService.createBatch(request, 10L));
    }

    @Test
    void createBatch_rejectsDuplicateLotAndExpiry() {
        LocalDate exp = LocalDate.now().plusDays(20);
        when(productRepository.findByIdWithCategory(1L)).thenReturn(Optional.of(activeProduct(1L)));
        when(productBatchRepository.existsByProductIdAndLotNumberIgnoreCaseAndExpiryDate(1L, "LOT-1", exp))
                .thenReturn(true);

        ProductBatchRequest request = new ProductBatchRequest(
                1L, "LOT-1", null, exp, new BigDecimal("50.00"), null, new BigDecimal("40.00"), 10, null
        );

        assertThrows(DuplicateResourceException.class, () -> batchService.createBatch(request, 10L));
    }

    @Test
    void getBatchByQrToken_flagsNearExpiryWithin30Days() {
        ProductBatch batch = ProductBatch.builder()
                .id(5L)
                .product(activeProduct(1L))
                .lotNumber("LOT-SOON")
                .expiryDate(LocalDate.now().plusDays(10))
                .mrp(new BigDecimal("40.00"))
                .sellingPrice(new BigDecimal("40.00"))
                .purchaseCost(new BigDecimal("32.00"))
                .receivedQuantity(20)
                .availableQuantity(15)
                .qrToken("qr-uuid-123")
                .active(true)
                .createdAt(Instant.now())
                .build();

        when(productBatchRepository.findByQrTokenWithProduct("qr-uuid-123")).thenReturn(Optional.of(batch));
        when(productBatchRepository.findByQrTokenWithProduct("unknown")).thenReturn(Optional.empty());

        ProductBatchResponse res = batchService.getBatchByQrToken("qr-uuid-123");
        assertTrue(res.nearExpiry());
        assertFalse(res.expired());
        assertThrows(ResourceNotFoundException.class, () -> batchService.getBatchByQrToken("unknown"));
    }

    private Product activeProduct(Long id) {
        Category cat = Category.builder().id(1L).name("Dairy").active(true).build();
        return Product.builder()
                .id(id)
                .category(cat)
                .name("Amul Gold Milk 1L")
                .brand("Amul")
                .barcode("8901262010016")
                .unit(ProductUnit.PACK)
                .taxRate(new BigDecimal("5.00"))
                .minStockThreshold(10)
                .active(true)
                .build();
    }
}
