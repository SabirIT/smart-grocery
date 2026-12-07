package com.smartgrocery.service;

import com.smartgrocery.dto.request.CustomerPaymentRequest;
import com.smartgrocery.dto.request.SupplierPaymentRequest;
import com.smartgrocery.dto.response.CustomerDueSummaryResponse;
import com.smartgrocery.dto.response.PaymentResponse;
import com.smartgrocery.dto.response.SupplierDueSummaryResponse;
import com.smartgrocery.entity.Customer;
import com.smartgrocery.entity.Payment;
import com.smartgrocery.entity.PaymentAllocation;
import com.smartgrocery.entity.Purchase;
import com.smartgrocery.entity.Sale;
import com.smartgrocery.entity.Supplier;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.PartyType;
import com.smartgrocery.enums.PaymentDirection;
import com.smartgrocery.enums.PaymentMethod;
import com.smartgrocery.enums.PurchaseStatus;
import com.smartgrocery.enums.SaleStatus;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.mapper.PaymentMapper;
import com.smartgrocery.repository.CustomerRepository;
import com.smartgrocery.repository.PaymentAllocationRepository;
import com.smartgrocery.repository.PaymentRepository;
import com.smartgrocery.repository.ProductReturnRepository;
import com.smartgrocery.repository.PurchaseRepository;
import com.smartgrocery.repository.SaleRepository;
import com.smartgrocery.repository.SupplierRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.impl.PaymentServiceImpl;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private PaymentAllocationRepository paymentAllocationRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private SupplierRepository supplierRepository;
    @Mock
    private SaleRepository saleRepository;
    @Mock
    private PurchaseRepository purchaseRepository;
    @Mock
    private ProductReturnRepository productReturnRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AuditLogService auditLogService;

    private PaymentServiceImpl paymentService;

    private Customer customer;
    private Supplier supplier;
    private User actor;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentServiceImpl(
                paymentRepository,
                paymentAllocationRepository,
                customerRepository,
                supplierRepository,
                saleRepository,
                purchaseRepository,
                productReturnRepository,
                userRepository,
                new PaymentMapper(),
                auditLogService
        );

        customer = Customer.builder().id(10L).name("Aarav").phone("9876543210").registrationDate(LocalDate.now()).active(true).build();
        supplier = Supplier.builder().id(20L).name("Metro Wholesale").contactNumber("9988776655").active(true).build();
        actor = User.builder().id(1L).username("owner").fullName("Owner").email("o@sg.local").passwordHash("x").active(true).build();
    }

    @Test
    void getCustomerDueSummary_accountsForReturnsAndPayments() {
        Sale sale1 = Sale.builder().id(101L).invoiceNumber("INV-1").customer(customer).cashier(actor)
                .grandTotal(new BigDecimal("500.00")).saleStatus(SaleStatus.PARTIALLY_RETURNED).saleDate(Instant.now().minusSeconds(3600)).build();
        Sale sale2 = Sale.builder().id(102L).invoiceNumber("INV-2").customer(customer).cashier(actor)
                .grandTotal(new BigDecimal("300.00")).saleStatus(SaleStatus.COMPLETED).saleDate(Instant.now()).build();

        when(customerRepository.findById(10L)).thenReturn(Optional.of(customer));
        when(saleRepository.findByCustomerIdOrderBySaleDateAscIdAsc(10L)).thenReturn(List.of(sale1, sale2));
        when(productReturnRepository.sumCompletedRefundBySaleIds(List.of(101L, 102L)))
                .thenReturn(List.<Object[]>of(new Object[]{101L, new BigDecimal("100.00")}));
        when(paymentAllocationRepository.sumAllocatedBySaleIds(List.of(101L, 102L)))
                .thenReturn(List.<Object[]>of(new Object[]{101L, new BigDecimal("250.00")}));
        when(paymentRepository.sumNetPaidByCustomerId(10L)).thenReturn(new BigDecimal("250.00"));

        CustomerDueSummaryResponse res = paymentService.getCustomerDueSummary(10L);

        assertEquals(new BigDecimal("800.00"), res.totalSalesAmount());
        assertEquals(new BigDecimal("100.00"), res.totalReturnsAmount());
        assertEquals(new BigDecimal("700.00"), res.netBilledAmount());
        assertEquals(new BigDecimal("250.00"), res.totalPaidAmount());
        assertEquals(new BigDecimal("450.00"), res.outstandingDue());
        assertEquals(2, res.openInvoices().size());
        assertEquals(new BigDecimal("150.00"), res.openInvoices().get(0).dueAmount());
        assertEquals(new BigDecimal("300.00"), res.openInvoices().get(1).dueAmount());
    }

    @Test
    void recordCustomerPayment_autoAllocatesFifoAcrossOpenInvoices() {
        Sale sale1 = Sale.builder().id(101L).invoiceNumber("INV-1").customer(customer).cashier(actor)
                .grandTotal(new BigDecimal("150.00")).saleStatus(SaleStatus.COMPLETED).saleDate(Instant.now().minusSeconds(3600)).build();
        Sale sale2 = Sale.builder().id(102L).invoiceNumber("INV-2").customer(customer).cashier(actor)
                .grandTotal(new BigDecimal("300.00")).saleStatus(SaleStatus.COMPLETED).saleDate(Instant.now()).build();

        when(customerRepository.findById(10L)).thenReturn(Optional.of(customer));
        when(userRepository.findById(1L)).thenReturn(Optional.of(actor));
        when(saleRepository.findByCustomerIdOrderBySaleDateAscIdAsc(10L)).thenReturn(List.of(sale1, sale2));
        when(productReturnRepository.sumCompletedRefundBySaleIds(List.of(101L, 102L))).thenReturn(List.of());
        when(paymentAllocationRepository.sumAllocatedBySaleIds(List.of(101L, 102L))).thenReturn(List.of());
        when(paymentRepository.sumNetPaidByCustomerId(10L)).thenReturn(BigDecimal.ZERO);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(500L);
            p.setPaymentDate(Instant.now());
            return p;
        });
        when(paymentAllocationRepository.save(any(PaymentAllocation.class))).thenAnswer(inv -> inv.getArgument(0));

        CustomerPaymentRequest req = new CustomerPaymentRequest(
                10L, new BigDecimal("250.00"), PaymentMethod.UPI, "UPI-123", "Due settlement", null
        );
        PaymentResponse res = paymentService.recordCustomerPayment(req, 1L);

        assertEquals(PartyType.CUSTOMER, res.partyType());
        assertEquals(PaymentDirection.INBOUND, res.direction());
        assertEquals(2, res.allocations().size());
        assertEquals(new BigDecimal("150.00"), res.allocations().get(0).allocatedAmount());
        assertEquals(new BigDecimal("100.00"), res.allocations().get(1).allocatedAmount());
        verify(paymentAllocationRepository, times(2)).save(any(PaymentAllocation.class));
        verify(auditLogService).record(eq(1L), eq("CUSTOMER_PAYMENT_RECORDED"), eq("Payment"), eq(500L), any());
    }

    @Test
    void recordCustomerPayment_rejectsOverpaymentExceedingDue() {
        Sale sale1 = Sale.builder().id(101L).invoiceNumber("INV-1").customer(customer).cashier(actor)
                .grandTotal(new BigDecimal("100.00")).saleStatus(SaleStatus.COMPLETED).saleDate(Instant.now()).build();

        when(customerRepository.findById(10L)).thenReturn(Optional.of(customer));
        when(userRepository.findById(1L)).thenReturn(Optional.of(actor));
        when(saleRepository.findByCustomerIdOrderBySaleDateAscIdAsc(10L)).thenReturn(List.of(sale1));
        when(productReturnRepository.sumCompletedRefundBySaleIds(List.of(101L))).thenReturn(List.of());
        when(paymentAllocationRepository.sumAllocatedBySaleIds(List.of(101L))).thenReturn(List.of());
        when(paymentRepository.sumNetPaidByCustomerId(10L)).thenReturn(BigDecimal.ZERO);

        CustomerPaymentRequest req = new CustomerPaymentRequest(
                10L, new BigDecimal("150.00"), PaymentMethod.CASH, null, null, null
        );

        assertThrows(BusinessRuleException.class, () -> paymentService.recordCustomerPayment(req, 1L));
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void recordSupplierPayment_recordsOutboundPaymentAndAllocatesToConfirmedPurchase() {
        Purchase purchase = Purchase.builder()
                .id(301L)
                .purchaseNumber("PUR-20261204-1111")
                .supplier(supplier)
                .purchaseDate(LocalDate.now())
                .totalAmount(new BigDecimal("1000.00"))
                .status(PurchaseStatus.CONFIRMED)
                .createdBy(actor)
                .build();

        when(supplierRepository.findById(20L)).thenReturn(Optional.of(supplier));
        when(userRepository.findById(1L)).thenReturn(Optional.of(actor));
        when(purchaseRepository.findBySupplierIdAndStatusOrderByPurchaseDateAscIdAsc(20L, PurchaseStatus.CONFIRMED))
                .thenReturn(List.of(purchase));
        when(paymentAllocationRepository.sumAllocatedByPurchaseIds(List.of(301L))).thenReturn(List.of());
        when(paymentRepository.sumNetPaidBySupplierId(20L)).thenReturn(BigDecimal.ZERO);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(600L);
            return p;
        });
        when(paymentAllocationRepository.save(any(PaymentAllocation.class))).thenAnswer(inv -> inv.getArgument(0));

        SupplierPaymentRequest req = new SupplierPaymentRequest(
                20L, new BigDecimal("600.00"), PaymentMethod.BANK_TRANSFER, "NEFT-99", "Partial bill pay", null
        );
        PaymentResponse res = paymentService.recordSupplierPayment(req, 1L);

        assertEquals(PartyType.SUPPLIER, res.partyType());
        assertEquals(PaymentDirection.OUTBOUND, res.direction());
        assertEquals(1, res.allocations().size());
        assertEquals(new BigDecimal("600.00"), res.allocations().get(0).allocatedAmount());
        verify(auditLogService).record(eq(1L), eq("SUPPLIER_PAYMENT_RECORDED"), eq("Payment"), eq(600L), any());
    }

    @Test
    void getSupplierDueSummary_calculatesOutstandingPayable() {
        Purchase purchase = Purchase.builder()
                .id(301L)
                .purchaseNumber("PUR-1")
                .supplier(supplier)
                .purchaseDate(LocalDate.now())
                .totalAmount(new BigDecimal("1000.00"))
                .status(PurchaseStatus.CONFIRMED)
                .createdBy(actor)
                .build();

        when(supplierRepository.findById(20L)).thenReturn(Optional.of(supplier));
        when(purchaseRepository.findBySupplierIdAndStatusOrderByPurchaseDateAscIdAsc(20L, PurchaseStatus.CONFIRMED))
                .thenReturn(List.of(purchase));
        when(paymentAllocationRepository.sumAllocatedByPurchaseIds(List.of(301L)))
                .thenReturn(List.<Object[]>of(new Object[]{301L, new BigDecimal("600.00")}));
        when(paymentRepository.sumNetPaidBySupplierId(20L)).thenReturn(new BigDecimal("600.00"));

        SupplierDueSummaryResponse res = paymentService.getSupplierDueSummary(20L);

        assertEquals(new BigDecimal("1000.00"), res.totalConfirmedPurchases());
        assertEquals(new BigDecimal("600.00"), res.totalPaidAmount());
        assertEquals(new BigDecimal("400.00"), res.outstandingPayable());
        assertEquals(1, res.openPurchases().size());
    }
}
