package com.smartgrocery.service;

import com.smartgrocery.dto.request.SaleItemRequest;
import com.smartgrocery.dto.request.SaleRequest;
import com.smartgrocery.dto.response.SaleResponse;
import com.smartgrocery.entity.Category;
import com.smartgrocery.entity.Customer;
import com.smartgrocery.entity.Payment;
import com.smartgrocery.entity.PaymentAllocation;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.Sale;
import com.smartgrocery.entity.StockMovement;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.PaymentMethod;
import com.smartgrocery.enums.ProductUnit;
import com.smartgrocery.enums.SaleStatus;
import com.smartgrocery.enums.StockMovementType;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.mapper.SaleMapper;
import com.smartgrocery.repository.CustomerRepository;
import com.smartgrocery.repository.PaymentAllocationRepository;
import com.smartgrocery.repository.PaymentRepository;
import com.smartgrocery.repository.ProductBatchRepository;
import com.smartgrocery.repository.ProductRepository;
import com.smartgrocery.repository.SaleRepository;
import com.smartgrocery.repository.StockMovementRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.impl.SaleServiceImpl;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleServiceImplTest {

    @Mock
    private SaleRepository saleRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductBatchRepository productBatchRepository;
    @Mock
    private StockMovementRepository stockMovementRepository;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private PaymentAllocationRepository paymentAllocationRepository;
    @Mock
    private AuditLogService auditLogService;

    private SaleServiceImpl saleService;

    private User cashier;
    private Product product;
    private Customer customer;

    @BeforeEach
    void setUp() {
        saleService = new SaleServiceImpl(
                saleRepository,
                customerRepository,
                userRepository,
                productRepository,
                productBatchRepository,
                stockMovementRepository,
                paymentRepository,
                paymentAllocationRepository,
                new SaleMapper(),
                auditLogService
        );

        cashier = User.builder()
                .id(2L)
                .username("staff1")
                .fullName("Cashier One")
                .email("staff1@smartgrocery.local")
                .passwordHash("encoded")
                .active(true)
                .build();

        Category cat = Category.builder()
                .id(1L)
                .name("Dairy")
                .defaultTaxRate(new BigDecimal("5.00"))
                .active(true)
                .build();

        product = Product.builder()
                .id(5L)
                .category(cat)
                .name("Ghee 500ml")
                .brand("Amul")
                .barcode("8901234567890")
                .unit(ProductUnit.BOTTLE)
                .taxRate(new BigDecimal("5.00"))
                .active(true)
                .build();

        customer = Customer.builder()
                .id(20L)
                .name("Aarav Mehta")
                .phone("9876543210")
                .registrationDate(LocalDate.now().minusMonths(1))
                .active(true)
                .build();
    }

    @Test
    void createSale_splitsAcrossFefoBatchesAndCalculatesInclusiveGst() {
        ProductBatch earliest = ProductBatch.builder()
                .id(101L)
                .product(product)
                .lotNumber("LOT-EARLY")
                .expiryDate(LocalDate.now().plusDays(15))
                .mrp(new BigDecimal("110.00"))
                .sellingPrice(new BigDecimal("105.00"))
                .purchaseCost(new BigDecimal("80.00"))
                .receivedQuantity(10)
                .availableQuantity(2)
                .active(true)
                .build();

        ProductBatch later = ProductBatch.builder()
                .id(102L)
                .product(product)
                .lotNumber("LOT-LATER")
                .expiryDate(LocalDate.now().plusDays(90))
                .mrp(new BigDecimal("110.00"))
                .sellingPrice(new BigDecimal("105.00"))
                .purchaseCost(new BigDecimal("82.00"))
                .receivedQuantity(10)
                .availableQuantity(5)
                .active(true)
                .build();

        String idem = UUID.randomUUID().toString();
        SaleRequest request = new SaleRequest(
                idem,
                null,
                BigDecimal.ZERO,
                new BigDecimal("420.00"),
                PaymentMethod.CASH,
                null,
                List.of(new SaleItemRequest(null, "8901234567890", null, null, 4, BigDecimal.ZERO))
        );

        when(saleRepository.findByIdempotencyKeyWithDetails(idem)).thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(cashier));
        when(productRepository.findByBarcodeWithCategory("8901234567890")).thenReturn(Optional.of(product));
        when(productBatchRepository.findEligibleFefoBatchesForUpdate(eq(5L), any(LocalDate.class)))
                .thenReturn(List.of(earliest, later));
        when(saleRepository.save(any(Sale.class))).thenAnswer(inv -> {
            Sale s = inv.getArgument(0);
            s.setId(900L);
            s.setSaleDate(Instant.now());
            return s;
        });

        SaleResponse res = saleService.createSale(request, 2L);

        assertEquals(0, earliest.getAvailableQuantity());
        assertEquals(3, later.getAvailableQuantity());
        assertEquals(2, res.items().size());
        assertEquals(new BigDecimal("420.00"), res.subtotal());
        assertEquals(new BigDecimal("20.00"), res.taxAmount());
        assertEquals(new BigDecimal("420.00"), res.grandTotal());
        assertEquals(new BigDecimal("420.00"), res.paidAmount());
        assertEquals(new BigDecimal("0.00"), res.dueAmount());
        assertEquals(SaleStatus.COMPLETED, res.saleStatus());

        ArgumentCaptor<StockMovement> smCaptor = ArgumentCaptor.forClass(StockMovement.class);
        verify(stockMovementRepository, times(2)).save(smCaptor.capture());
        assertEquals(StockMovementType.SALE, smCaptor.getAllValues().get(0).getMovementType());
        assertEquals(-2, smCaptor.getAllValues().get(0).getQuantityDelta());
        assertEquals(-2, smCaptor.getAllValues().get(1).getQuantityDelta());
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void createSale_idempotentReplayReturnsExistingSaleWithoutTouchingStock() {
        String idem = UUID.randomUUID().toString();
        Sale existing = Sale.builder()
                .id(901L)
                .invoiceNumber("INV-20261204-AAAA1111")
                .idempotencyKey(idem)
                .cashier(cashier)
                .subtotal(new BigDecimal("105.00"))
                .discountAmount(BigDecimal.ZERO)
                .taxAmount(new BigDecimal("5.00"))
                .grandTotal(new BigDecimal("105.00"))
                .saleStatus(SaleStatus.COMPLETED)
                .saleDate(Instant.now())
                .build();

        SaleRequest request = new SaleRequest(
                idem, null, null, null, null, null,
                List.of(new SaleItemRequest(5L, null, null, null, 1, null))
        );

        when(saleRepository.findByIdempotencyKeyWithDetails(idem)).thenReturn(Optional.of(existing));

        SaleResponse res = saleService.createSale(request, 2L);

        assertEquals(901L, res.id());
        verify(productBatchRepository, never()).findEligibleFefoBatchesForUpdate(any(), any());
        verify(saleRepository, never()).save(any());
    }

    @Test
    void createSale_blocksPartialPaymentForWalkInCustomer() {
        ProductBatch batch = ProductBatch.builder()
                .id(101L)
                .product(product)
                .lotNumber("LOT-1")
                .expiryDate(LocalDate.now().plusDays(30))
                .mrp(new BigDecimal("110.00"))
                .sellingPrice(new BigDecimal("100.00"))
                .purchaseCost(new BigDecimal("80.00"))
                .availableQuantity(5)
                .active(true)
                .build();

        String idem = UUID.randomUUID().toString();
        SaleRequest request = new SaleRequest(
                idem, null, null, new BigDecimal("50.00"), PaymentMethod.CASH, null,
                List.of(new SaleItemRequest(5L, null, null, null, 1, null))
        );

        when(saleRepository.findByIdempotencyKeyWithDetails(idem)).thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(cashier));
        when(productRepository.findByIdWithCategory(5L)).thenReturn(Optional.of(product));
        when(productBatchRepository.findEligibleFefoBatchesForUpdate(eq(5L), any(LocalDate.class)))
                .thenReturn(List.of(batch));

        assertThrows(BusinessRuleException.class, () -> saleService.createSale(request, 2L));
        verify(saleRepository, never()).save(any());
    }

    @Test
    void createSale_allowsPartialCreditForRegisteredCustomerAndAllocatesPayment() {
        ProductBatch batch = ProductBatch.builder()
                .id(101L)
                .product(product)
                .lotNumber("LOT-1")
                .expiryDate(LocalDate.now().plusDays(30))
                .mrp(new BigDecimal("210.00"))
                .sellingPrice(new BigDecimal("210.00"))
                .purchaseCost(new BigDecimal("160.00"))
                .availableQuantity(5)
                .active(true)
                .build();

        String idem = UUID.randomUUID().toString();
        SaleRequest request = new SaleRequest(
                idem,
                20L,
                new BigDecimal("10.00"),
                new BigDecimal("100.00"),
                PaymentMethod.UPI,
                "UPI-REF-888",
                List.of(new SaleItemRequest(5L, null, null, null, 1, BigDecimal.ZERO))
        );

        when(saleRepository.findByIdempotencyKeyWithDetails(idem)).thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(cashier));
        when(customerRepository.findById(20L)).thenReturn(Optional.of(customer));
        when(productRepository.findByIdWithCategory(5L)).thenReturn(Optional.of(product));
        when(productBatchRepository.findEligibleFefoBatchesForUpdate(eq(5L), any(LocalDate.class)))
                .thenReturn(List.of(batch));
        when(saleRepository.save(any(Sale.class))).thenAnswer(inv -> {
            Sale s = inv.getArgument(0);
            s.setId(905L);
            s.setSaleDate(Instant.now());
            return s;
        });
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(700L);
            return p;
        });

        SaleResponse res = saleService.createSale(request, 2L);

        assertEquals(new BigDecimal("210.00"), res.subtotal());
        assertEquals(new BigDecimal("10.00"), res.discountAmount());
        assertEquals(new BigDecimal("200.00"), res.grandTotal());
        assertEquals(new BigDecimal("100.00"), res.paidAmount());
        assertEquals(new BigDecimal("100.00"), res.dueAmount());

        verify(paymentRepository).save(any(Payment.class));
        verify(paymentAllocationRepository).save(any(PaymentAllocation.class));
        verify(auditLogService).record(eq(2L), eq("SALE_COMPLETED"), eq("Sale"), eq(905L), any());
    }

    @Test
    void createSale_rejectsWhenAvailableStockInsufficient() {
        ProductBatch batch = ProductBatch.builder()
                .id(101L)
                .product(product)
                .lotNumber("LOT-1")
                .expiryDate(LocalDate.now().plusDays(30))
                .mrp(new BigDecimal("100.00"))
                .sellingPrice(new BigDecimal("100.00"))
                .purchaseCost(new BigDecimal("80.00"))
                .availableQuantity(2)
                .active(true)
                .build();

        String idem = UUID.randomUUID().toString();
        SaleRequest request = new SaleRequest(
                idem, null, null, null, null, null,
                List.of(new SaleItemRequest(5L, null, null, null, 5, null))
        );

        when(saleRepository.findByIdempotencyKeyWithDetails(idem)).thenReturn(Optional.empty());
        when(userRepository.findById(2L)).thenReturn(Optional.of(cashier));
        when(productRepository.findByIdWithCategory(5L)).thenReturn(Optional.of(product));
        when(productBatchRepository.findEligibleFefoBatchesForUpdate(eq(5L), any(LocalDate.class)))
                .thenReturn(List.of(batch));

        assertThrows(BusinessRuleException.class, () -> saleService.createSale(request, 2L));
        verify(saleRepository, never()).save(any());
    }
}
