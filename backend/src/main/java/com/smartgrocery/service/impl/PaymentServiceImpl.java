package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.CustomerPaymentRequest;
import com.smartgrocery.dto.request.PaymentAllocationTargetRequest;
import com.smartgrocery.dto.request.SupplierPaymentRequest;
import com.smartgrocery.dto.response.CustomerDueSummaryResponse;
import com.smartgrocery.dto.response.OpenPurchaseDueResponse;
import com.smartgrocery.dto.response.OpenSaleDueResponse;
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
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.PaymentMapper;
import com.smartgrocery.repository.CustomerRepository;
import com.smartgrocery.repository.PaymentAllocationRepository;
import com.smartgrocery.repository.PaymentRepository;
import com.smartgrocery.repository.ProductReturnRepository;
import com.smartgrocery.repository.PurchaseRepository;
import com.smartgrocery.repository.SaleRepository;
import com.smartgrocery.repository.SupplierRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final PaymentRepository paymentRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final CustomerRepository customerRepository;
    private final SupplierRepository supplierRepository;
    private final SaleRepository saleRepository;
    private final PurchaseRepository purchaseRepository;
    private final ProductReturnRepository productReturnRepository;
    private final UserRepository userRepository;
    private final PaymentMapper paymentMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public PaymentResponse recordCustomerPayment(CustomerPaymentRequest request, Long actorUserId) {
        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with id: " + request.customerId()));

        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + actorUserId));

        CustomerDueSummaryResponse dueSummary = buildCustomerDueSummary(customer);
        BigDecimal paymentAmount = request.amount().setScale(2, RoundingMode.HALF_UP);

        if (paymentAmount.compareTo(dueSummary.outstandingDue()) > 0) {
            throw new BusinessRuleException(
                    "PAYMENT_EXCEEDS_DUE",
                    "Payment amount (" + paymentAmount + ") exceeds customer outstanding due ("
                            + dueSummary.outstandingDue() + ")."
            );
        }

        List<Sale> customerSales = saleRepository.findByCustomerIdOrderBySaleDateAscIdAsc(customer.getId());
        Map<Long, Sale> saleMap = customerSales.stream()
                .collect(Collectors.toMap(Sale::getId, Function.identity()));
        Map<Long, OpenSaleDueResponse> openMap = dueSummary.openInvoices().stream()
                .collect(Collectors.toMap(OpenSaleDueResponse::saleId, Function.identity()));

        Payment payment = Payment.builder()
                .partyType(PartyType.CUSTOMER)
                .direction(PaymentDirection.INBOUND)
                .customer(customer)
                .amount(paymentAmount)
                .paymentMethod(request.paymentMethod())
                .transactionReference(trimOrNull(request.transactionReference()))
                .notes(trimOrNull(request.notes()))
                .recordedBy(actor)
                .build();
        Payment savedPayment = paymentRepository.save(payment);

        List<PaymentAllocation> savedAllocations = new ArrayList<>();
        if (request.allocations() != null && !request.allocations().isEmpty()) {
            BigDecimal allocatedTotal = ZERO;
            Set<Long> seenSaleIds = new HashSet<>();
            for (PaymentAllocationTargetRequest allocReq : request.allocations()) {
                if (!seenSaleIds.add(allocReq.targetId())) {
                    throw new BusinessRuleException(
                            "DUPLICATE_ALLOCATION_TARGET",
                            "Duplicate sale ID " + allocReq.targetId() + " in allocations."
                    );
                }
                Sale sale = saleMap.get(allocReq.targetId());
                if (sale == null) {
                    throw new BusinessRuleException(
                            "ALLOCATION_TARGET_MISMATCH",
                            "Invoice ID " + allocReq.targetId() + " does not belong to customer " + customer.getName()
                    );
                }
                OpenSaleDueResponse openDue = openMap.get(allocReq.targetId());
                BigDecimal allocAmount = allocReq.amount().setScale(2, RoundingMode.HALF_UP);
                if (openDue == null || allocAmount.compareTo(openDue.dueAmount()) > 0) {
                    BigDecimal maxDue = openDue != null ? openDue.dueAmount() : ZERO;
                    throw new BusinessRuleException(
                            "ALLOCATION_EXCEEDS_INVOICE_DUE",
                            "Allocation (" + allocAmount + ") exceeds due (" + maxDue
                                    + ") for invoice " + sale.getInvoiceNumber()
                    );
                }
                allocatedTotal = allocatedTotal.add(allocAmount);
                savedAllocations.add(paymentAllocationRepository.save(PaymentAllocation.builder()
                        .payment(savedPayment)
                        .sale(sale)
                        .allocatedAmount(allocAmount)
                        .build()));
            }
            if (allocatedTotal.compareTo(paymentAmount) > 0) {
                throw new BusinessRuleException(
                        "ALLOCATION_EXCEEDS_PAYMENT",
                        "Sum of allocated amounts (" + allocatedTotal + ") cannot exceed payment amount (" + paymentAmount + ")."
                );
            }
        } else {
            BigDecimal remaining = paymentAmount;
            for (OpenSaleDueResponse open : dueSummary.openInvoices()) {
                if (remaining.compareTo(ZERO) <= 0) {
                    break;
                }
                BigDecimal alloc = remaining.min(open.dueAmount()).setScale(2, RoundingMode.HALF_UP);
                if (alloc.compareTo(ZERO) > 0) {
                    savedAllocations.add(paymentAllocationRepository.save(PaymentAllocation.builder()
                            .payment(savedPayment)
                            .sale(saleMap.get(open.saleId()))
                            .allocatedAmount(alloc)
                            .build()));
                    remaining = remaining.subtract(alloc);
                }
            }
        }

        auditLogService.record(
                actorUserId,
                "CUSTOMER_PAYMENT_RECORDED",
                "Payment",
                savedPayment.getId(),
                "Recorded customer payment of " + paymentAmount + " via " + savedPayment.getPaymentMethod()
                        + " for customerId=" + customer.getId()
        );

        return paymentMapper.toResponse(savedPayment, savedAllocations);
    }

    @Override
    @Transactional
    public PaymentResponse recordSupplierPayment(SupplierPaymentRequest request, Long actorUserId) {
        Supplier supplier = supplierRepository.findById(request.supplierId())
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with id: " + request.supplierId()));

        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + actorUserId));

        SupplierDueSummaryResponse dueSummary = buildSupplierDueSummary(supplier);
        BigDecimal paymentAmount = request.amount().setScale(2, RoundingMode.HALF_UP);

        if (paymentAmount.compareTo(dueSummary.outstandingPayable()) > 0) {
            throw new BusinessRuleException(
                    "PAYMENT_EXCEEDS_DUE",
                    "Payment amount (" + paymentAmount + ") exceeds supplier payable balance ("
                            + dueSummary.outstandingPayable() + ")."
            );
        }

        List<Purchase> confirmedPurchases = purchaseRepository
                .findBySupplierIdAndStatusOrderByPurchaseDateAscIdAsc(supplier.getId(), PurchaseStatus.CONFIRMED);
        Map<Long, Purchase> purchaseMap = confirmedPurchases.stream()
                .collect(Collectors.toMap(Purchase::getId, Function.identity()));
        Map<Long, OpenPurchaseDueResponse> openMap = dueSummary.openPurchases().stream()
                .collect(Collectors.toMap(OpenPurchaseDueResponse::purchaseId, Function.identity()));

        Payment payment = Payment.builder()
                .partyType(PartyType.SUPPLIER)
                .direction(PaymentDirection.OUTBOUND)
                .supplier(supplier)
                .amount(paymentAmount)
                .paymentMethod(request.paymentMethod())
                .transactionReference(trimOrNull(request.transactionReference()))
                .notes(trimOrNull(request.notes()))
                .recordedBy(actor)
                .build();
        Payment savedPayment = paymentRepository.save(payment);

        List<PaymentAllocation> savedAllocations = new ArrayList<>();
        if (request.allocations() != null && !request.allocations().isEmpty()) {
            BigDecimal allocatedTotal = ZERO;
            Set<Long> seenPurchaseIds = new HashSet<>();
            for (PaymentAllocationTargetRequest allocReq : request.allocations()) {
                if (!seenPurchaseIds.add(allocReq.targetId())) {
                    throw new BusinessRuleException(
                            "DUPLICATE_ALLOCATION_TARGET",
                            "Duplicate purchase ID " + allocReq.targetId() + " in allocations."
                    );
                }
                Purchase purchase = purchaseMap.get(allocReq.targetId());
                if (purchase == null) {
                    throw new BusinessRuleException(
                            "ALLOCATION_TARGET_MISMATCH",
                            "Confirmed purchase ID " + allocReq.targetId() + " does not belong to supplier " + supplier.getName()
                    );
                }
                OpenPurchaseDueResponse openDue = openMap.get(allocReq.targetId());
                BigDecimal allocAmount = allocReq.amount().setScale(2, RoundingMode.HALF_UP);
                if (openDue == null || allocAmount.compareTo(openDue.dueAmount()) > 0) {
                    BigDecimal maxDue = openDue != null ? openDue.dueAmount() : ZERO;
                    throw new BusinessRuleException(
                            "ALLOCATION_EXCEEDS_PURCHASE_DUE",
                            "Allocation (" + allocAmount + ") exceeds due (" + maxDue
                                    + ") for purchase " + purchase.getPurchaseNumber()
                    );
                }
                allocatedTotal = allocatedTotal.add(allocAmount);
                savedAllocations.add(paymentAllocationRepository.save(PaymentAllocation.builder()
                        .payment(savedPayment)
                        .purchase(purchase)
                        .allocatedAmount(allocAmount)
                        .build()));
            }
            if (allocatedTotal.compareTo(paymentAmount) > 0) {
                throw new BusinessRuleException(
                        "ALLOCATION_EXCEEDS_PAYMENT",
                        "Sum of allocated amounts (" + allocatedTotal + ") cannot exceed payment amount (" + paymentAmount + ")."
                );
            }
        } else {
            BigDecimal remaining = paymentAmount;
            for (OpenPurchaseDueResponse open : dueSummary.openPurchases()) {
                if (remaining.compareTo(ZERO) <= 0) {
                    break;
                }
                BigDecimal alloc = remaining.min(open.dueAmount()).setScale(2, RoundingMode.HALF_UP);
                if (alloc.compareTo(ZERO) > 0) {
                    savedAllocations.add(paymentAllocationRepository.save(PaymentAllocation.builder()
                            .payment(savedPayment)
                            .purchase(purchaseMap.get(open.purchaseId()))
                            .allocatedAmount(alloc)
                            .build()));
                    remaining = remaining.subtract(alloc);
                }
            }
        }

        auditLogService.record(
                actorUserId,
                "SUPPLIER_PAYMENT_RECORDED",
                "Payment",
                savedPayment.getId(),
                "Recorded supplier payout of " + paymentAmount + " via " + savedPayment.getPaymentMethod()
                        + " for supplierId=" + supplier.getId()
        );

        return paymentMapper.toResponse(savedPayment, savedAllocations);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerDueSummaryResponse getCustomerDueSummary(Long customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with id: " + customerId));
        return buildCustomerDueSummary(customer);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CustomerDueSummaryResponse> listCustomersWithDues() {
        return customerRepository.findAll().stream()
                .map(this::buildCustomerDueSummary)
                .filter(summary -> summary.outstandingDue().compareTo(ZERO) > 0)
                .sorted(Comparator.comparing(CustomerDueSummaryResponse::outstandingDue).reversed())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public SupplierDueSummaryResponse getSupplierDueSummary(Long supplierId) {
        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with id: " + supplierId));
        return buildSupplierDueSummary(supplier);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupplierDueSummaryResponse> listSuppliersWithDues() {
        return supplierRepository.findAll().stream()
                .map(this::buildSupplierDueSummary)
                .filter(summary -> summary.outstandingPayable().compareTo(ZERO) > 0)
                .sorted(Comparator.comparing(SupplierDueSummaryResponse::outstandingPayable).reversed())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaymentResponse> getCustomerPaymentHistory(Long customerId) {
        if (!customerRepository.existsById(customerId)) {
            throw new ResourceNotFoundException("Customer not found with id: " + customerId);
        }
        List<Payment> payments = paymentRepository.findCustomerPayments(customerId);
        if (payments.isEmpty()) {
            return List.of();
        }
        List<Long> paymentIds = payments.stream().map(Payment::getId).toList();
        Map<Long, List<PaymentAllocation>> allocMap = paymentAllocationRepository
                .findByPaymentIdInWithTargets(paymentIds).stream()
                .collect(Collectors.groupingBy(pa -> pa.getPayment().getId()));
        return payments.stream()
                .map(p -> paymentMapper.toResponse(p, allocMap.getOrDefault(p.getId(), List.of())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PaymentResponse> listPayments(
            PartyType partyType,
            PaymentDirection direction,
            Long customerId,
            Long supplierId,
            PaymentMethod paymentMethod,
            LocalDate fromDate,
            LocalDate toDate,
            Pageable pageable
    ) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BusinessRuleException("INVALID_DATE_RANGE", "From date cannot be after to date.");
        }

        ZoneId zone = ZoneId.systemDefault();
        Instant fromInstant = fromDate != null ? fromDate.atStartOfDay(zone).toInstant() : null;
        Instant toInstant = toDate != null ? toDate.plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1) : null;

        Page<Payment> page = paymentRepository.searchPayments(
                partyType, direction, customerId, supplierId, paymentMethod, fromInstant, toInstant, pageable
        );
        if (page.isEmpty()) {
            return page.map(p -> paymentMapper.toResponse(p, List.of()));
        }

        List<Long> paymentIds = page.getContent().stream().map(Payment::getId).toList();
        Map<Long, Payment> hydrated = paymentRepository.findAllWithDetailsByIdIn(paymentIds).stream()
                .collect(Collectors.toMap(Payment::getId, Function.identity()));
        Map<Long, List<PaymentAllocation>> allocMap = paymentAllocationRepository
                .findByPaymentIdInWithTargets(paymentIds).stream()
                .collect(Collectors.groupingBy(pa -> pa.getPayment().getId()));

        return page.map(p -> paymentMapper.toResponse(
                hydrated.getOrDefault(p.getId(), p),
                allocMap.getOrDefault(p.getId(), List.of())
        ));
    }

    private CustomerDueSummaryResponse buildCustomerDueSummary(Customer customer) {
        List<Sale> sales = saleRepository.findByCustomerIdOrderBySaleDateAscIdAsc(customer.getId());
        if (sales.isEmpty()) {
            return new CustomerDueSummaryResponse(
                    customer.getId(),
                    customer.getName(),
                    customer.getPhone(),
                    ZERO, ZERO, ZERO, ZERO, ZERO,
                    List.of()
            );
        }

        List<Long> saleIds = sales.stream().map(Sale::getId).toList();
        Map<Long, BigDecimal> returnMap = new HashMap<>();
        for (Object[] row : productReturnRepository.sumCompletedRefundBySaleIds(saleIds)) {
            returnMap.put((Long) row[0], ((BigDecimal) row[1]).setScale(2, RoundingMode.HALF_UP));
        }

        Map<Long, BigDecimal> paidMap = new HashMap<>();
        for (Object[] row : paymentAllocationRepository.sumAllocatedBySaleIds(saleIds)) {
            paidMap.put((Long) row[0], ((BigDecimal) row[1]).setScale(2, RoundingMode.HALF_UP));
        }

        BigDecimal totalSales = ZERO;
        BigDecimal totalReturns = ZERO;
        List<OpenSaleDueResponse> openInvoices = new ArrayList<>();

        for (Sale sale : sales) {
            BigDecimal grandTotal = sale.getGrandTotal().setScale(2, RoundingMode.HALF_UP);
            BigDecimal returned = returnMap.getOrDefault(sale.getId(), ZERO);
            BigDecimal netSale = grandTotal.subtract(returned).max(ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal paidOnSale = paidMap.getOrDefault(sale.getId(), ZERO).max(ZERO);
            BigDecimal dueOnSale = netSale.subtract(paidOnSale).max(ZERO).setScale(2, RoundingMode.HALF_UP);

            totalSales = totalSales.add(grandTotal);
            totalReturns = totalReturns.add(returned);

            if (dueOnSale.compareTo(ZERO) > 0) {
                openInvoices.add(new OpenSaleDueResponse(
                        sale.getId(),
                        sale.getInvoiceNumber(),
                        sale.getSaleDate(),
                        grandTotal,
                        returned,
                        paidOnSale,
                        dueOnSale
                ));
            }
        }

        BigDecimal netBilled = totalSales.subtract(totalReturns).max(ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalPaid = paymentRepository.sumNetPaidByCustomerId(customer.getId());
        if (totalPaid == null) {
            totalPaid = ZERO;
        }
        totalPaid = totalPaid.max(ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal outstandingDue = netBilled.subtract(totalPaid).max(ZERO).setScale(2, RoundingMode.HALF_UP);

        return new CustomerDueSummaryResponse(
                customer.getId(),
                customer.getName(),
                customer.getPhone(),
                totalSales.setScale(2, RoundingMode.HALF_UP),
                totalReturns.setScale(2, RoundingMode.HALF_UP),
                netBilled,
                totalPaid,
                outstandingDue,
                openInvoices
        );
    }

    private SupplierDueSummaryResponse buildSupplierDueSummary(Supplier supplier) {
        List<Purchase> purchases = purchaseRepository
                .findBySupplierIdAndStatusOrderByPurchaseDateAscIdAsc(supplier.getId(), PurchaseStatus.CONFIRMED);
        if (purchases.isEmpty()) {
            return new SupplierDueSummaryResponse(
                    supplier.getId(),
                    supplier.getName(),
                    supplier.getContactNumber(),
                    ZERO, ZERO, ZERO,
                    List.of()
            );
        }

        List<Long> purchaseIds = purchases.stream().map(Purchase::getId).toList();
        Map<Long, BigDecimal> paidMap = new HashMap<>();
        for (Object[] row : paymentAllocationRepository.sumAllocatedByPurchaseIds(purchaseIds)) {
            paidMap.put((Long) row[0], ((BigDecimal) row[1]).setScale(2, RoundingMode.HALF_UP));
        }

        BigDecimal totalConfirmed = ZERO;
        List<OpenPurchaseDueResponse> openPurchases = new ArrayList<>();

        for (Purchase purchase : purchases) {
            BigDecimal total = purchase.getTotalAmount().setScale(2, RoundingMode.HALF_UP);
            BigDecimal paid = paidMap.getOrDefault(purchase.getId(), ZERO).max(ZERO);
            BigDecimal due = total.subtract(paid).max(ZERO).setScale(2, RoundingMode.HALF_UP);
            totalConfirmed = totalConfirmed.add(total);

            if (due.compareTo(ZERO) > 0) {
                openPurchases.add(new OpenPurchaseDueResponse(
                        purchase.getId(),
                        purchase.getPurchaseNumber(),
                        purchase.getSupplierInvoiceNo(),
                        purchase.getPurchaseDate(),
                        total,
                        paid,
                        due
                ));
            }
        }

        BigDecimal totalPaid = paymentRepository.sumNetPaidBySupplierId(supplier.getId());
        if (totalPaid == null) {
            totalPaid = ZERO;
        }
        totalPaid = totalPaid.max(ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal outstandingPayable = totalConfirmed.subtract(totalPaid).max(ZERO).setScale(2, RoundingMode.HALF_UP);

        return new SupplierDueSummaryResponse(
                supplier.getId(),
                supplier.getName(),
                supplier.getContactNumber(),
                totalConfirmed.setScale(2, RoundingMode.HALF_UP),
                totalPaid,
                outstandingPayable,
                openPurchases
        );
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
