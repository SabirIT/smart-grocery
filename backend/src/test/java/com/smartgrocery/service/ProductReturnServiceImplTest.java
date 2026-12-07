package com.smartgrocery.service;

import com.smartgrocery.dto.request.ProductReturnRequest;
import com.smartgrocery.dto.request.ReturnItemRequest;
import com.smartgrocery.dto.response.ProductReturnResponse;
import com.smartgrocery.entity.Category;
import com.smartgrocery.entity.Customer;
import com.smartgrocery.entity.Payment;
import com.smartgrocery.entity.PaymentAllocation;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.ProductReturn;
import com.smartgrocery.entity.Sale;
import com.smartgrocery.entity.SaleItem;
import com.smartgrocery.entity.StockMovement;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.PaymentMethod;
import com.smartgrocery.enums.ProductUnit;
import com.smartgrocery.enums.ReturnCondition;
import com.smartgrocery.enums.SaleStatus;
import com.smartgrocery.enums.StockMovementType;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.mapper.ProductReturnMapper;
import com.smartgrocery.repository.PaymentAllocationRepository;
import com.smartgrocery.repository.PaymentRepository;
import com.smartgrocery.repository.ProductBatchRepository;
import com.smartgrocery.repository.ProductReturnRepository;
import com.smartgrocery.repository.ReturnItemRepository;
import com.smartgrocery.repository.SaleRepository;
import com.smartgrocery.repository.StockMovementRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.impl.ProductReturnServiceImpl;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductReturnServiceImplTest {

    @Mock
    private ProductReturnRepository productReturnRepository;
    @Mock
    private ReturnItemRepository returnItemRepository;
    @Mock
    private SaleRepository saleRepository;
    @Mock
    private ProductBatchRepository productBatchRepository;
    @Mock
    private StockMovementRepository stockMovementRepository;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private PaymentAllocationRepository paymentAllocationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AuditLogService auditLogService;

    private ProductReturnServiceImpl returnService;

    private User admin;
    private Customer customer;
    private ProductBatch batch;
    private Sale sale;
    private SaleItem saleItem;

    @BeforeEach
    void setUp() {
        returnService = new ProductReturnServiceImpl(
                productReturnRepository,
                returnItemRepository,
                saleRepository,
                productBatchRepository,
                stockMovementRepository,
                paymentRepository,
                paymentAllocationRepository,
                userRepository,
                new ProductReturnMapper(),
                auditLogService
        );

        admin = User.builder().id(1L).username("owner").fullName("Owner").email("o@sg.local").passwordHash("x").active(true).build();
        customer = Customer.builder().id(20L).name("Aarav").phone("9876543210").registrationDate(LocalDate.now()).active(true).build();

        Category cat = Category.builder().id(1L).name("Snacks").defaultTaxRate(new BigDecimal("12.00")).active(true).build();
        Product product = Product.builder().id(5L).category(cat).name("Chips").brand("Lays").barcode("8901").unit(ProductUnit.PACK).active(true).build();

        batch = ProductBatch.builder()
                .id(101L)
                .product(product)
                .lotNumber("LOT-C1")
                .expiryDate(LocalDate.now().plusMonths(4))
                .availableQuantity(10)
                .damagedQuantity(0)
                .expiredQuantity(0)
                .returnedQuantity(0)
                .active(true)
                .build();

        sale = Sale.builder()
                .id(50L)
                .invoiceNumber("INV-20261204-1111")
                .customer(customer)
                .cashier(admin)
                .subtotal(new BigDecimal("200.00"))
                .discountAmount(BigDecimal.ZERO)
                .taxAmount(new BigDecimal("21.43"))
                .grandTotal(new BigDecimal("200.00"))
                .saleStatus(SaleStatus.COMPLETED)
                .saleDate(Instant.now())
                .build();

        saleItem = SaleItem.builder()
                .id(501L)
                .sale(sale)
                .productBatch(batch)
                .quantity(4)
                .unitMrp(new BigDecimal("50.00"))
                .unitSellingPrice(new BigDecimal("50.00"))
                .unitCostSnapshot(new BigDecimal("35.00"))
                .taxRateSnapshot(new BigDecimal("12.00"))
                .discountAmount(BigDecimal.ZERO)
                .taxAmount(new BigDecimal("21.43"))
                .lineTotal(new BigDecimal("200.00"))
                .build();
        sale.addItem(saleItem);
    }

    @Test
    void processReturn_resellableRestoresStockUpdatesSalePartiallyReturnedAndIssuesCashRefund() {
        ProductReturnRequest req = new ProductReturnRequest(
                50L,
                "Customer bought extra packs",
                true,
                PaymentMethod.CASH,
                null,
                List.of(new ReturnItemRequest(501L, 2, ReturnCondition.RESELLABLE))
        );

        when(saleRepository.findByIdWithDetails(50L)).thenReturn(Optional.of(sale));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(returnItemRepository.sumReturnedQuantityBySaleId(50L)).thenReturn(List.of());
        when(returnItemRepository.sumRefundedAmountBySaleId(50L)).thenReturn(List.of());
        when(productBatchRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(batch));
        when(productReturnRepository.save(any(ProductReturn.class))).thenAnswer(inv -> {
            ProductReturn pr = inv.getArgument(0);
            pr.setId(800L);
            pr.setReturnDate(Instant.now());
            return pr;
        });
        when(paymentAllocationRepository.sumAllocatedBySaleId(50L)).thenReturn(new BigDecimal("200.00"));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(910L);
            return p;
        });

        ProductReturnResponse res = returnService.processReturn(req, 1L);

        assertEquals(new BigDecimal("100.00"), res.totalRefundAmount());
        assertEquals(SaleStatus.PARTIALLY_RETURNED, sale.getSaleStatus());
        assertEquals(12, batch.getAvailableQuantity());
        assertEquals(2, batch.getReturnedQuantity());

        ArgumentCaptor<StockMovement> smCaptor = ArgumentCaptor.forClass(StockMovement.class);
        verify(stockMovementRepository).save(smCaptor.capture());
        assertEquals(StockMovementType.RETURN_RESELLABLE, smCaptor.getValue().getMovementType());
        assertEquals(2, smCaptor.getValue().getQuantityDelta());

        verify(paymentRepository).save(any(Payment.class));
        verify(paymentAllocationRepository).save(any(PaymentAllocation.class));
        verify(auditLogService).record(eq(1L), eq("RETURN_PROCESSED"), eq("ProductReturn"), eq(800L), any());
    }

    @Test
    void processReturn_damagedDoesNotRestoreAvailableStockAndMarksFullyReturned() {
        ProductReturnRequest req = new ProductReturnRequest(
                50L,
                "Torn packaging",
                false,
                null,
                null,
                List.of(new ReturnItemRequest(501L, 4, ReturnCondition.DAMAGED))
        );

        when(saleRepository.findByIdWithDetails(50L)).thenReturn(Optional.of(sale));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(returnItemRepository.sumReturnedQuantityBySaleId(50L)).thenReturn(List.of());
        when(returnItemRepository.sumRefundedAmountBySaleId(50L)).thenReturn(List.of());
        when(productBatchRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(batch));
        when(productReturnRepository.save(any(ProductReturn.class))).thenAnswer(inv -> {
            ProductReturn pr = inv.getArgument(0);
            pr.setId(801L);
            return pr;
        });

        ProductReturnResponse res = returnService.processReturn(req, 1L);

        assertEquals(new BigDecimal("200.00"), res.totalRefundAmount());
        assertEquals(SaleStatus.FULLY_RETURNED, sale.getSaleStatus());
        assertEquals(10, batch.getAvailableQuantity());
        assertEquals(4, batch.getDamagedQuantity());
        assertEquals(4, batch.getReturnedQuantity());
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void processReturn_rejectsQuantityExceedingRemainingReturnable() {
        ProductReturnRequest req = new ProductReturnRequest(
                50L,
                "Over return attempt",
                false,
                null,
                null,
                List.of(new ReturnItemRequest(501L, 3, ReturnCondition.RESELLABLE))
        );

        when(saleRepository.findByIdWithDetails(50L)).thenReturn(Optional.of(sale));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(returnItemRepository.sumReturnedQuantityBySaleId(50L))
                .thenReturn(List.<Object[]>of(new Object[]{501L, 2L}));

        assertThrows(BusinessRuleException.class, () -> returnService.processReturn(req, 1L));
        verify(productReturnRepository, never()).save(any());
    }

    @Test
    void processReturn_rejectsResellableOnExpiredBatch() {
        batch.setExpiryDate(LocalDate.now().minusDays(1));
        ProductReturnRequest req = new ProductReturnRequest(
                50L,
                "Expired pack",
                false,
                null,
                null,
                List.of(new ReturnItemRequest(501L, 1, ReturnCondition.RESELLABLE))
        );

        when(saleRepository.findByIdWithDetails(50L)).thenReturn(Optional.of(sale));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(returnItemRepository.sumReturnedQuantityBySaleId(50L)).thenReturn(List.of());
        when(returnItemRepository.sumRefundedAmountBySaleId(50L)).thenReturn(List.of());
        when(productBatchRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(batch));

        assertThrows(BusinessRuleException.class, () -> returnService.processReturn(req, 1L));
    }
}
