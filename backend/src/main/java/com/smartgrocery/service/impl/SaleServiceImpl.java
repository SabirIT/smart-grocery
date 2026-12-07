package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.SaleItemRequest;
import com.smartgrocery.dto.request.SaleRequest;
import com.smartgrocery.dto.response.SaleResponse;
import com.smartgrocery.entity.Customer;
import com.smartgrocery.entity.Payment;
import com.smartgrocery.entity.PaymentAllocation;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.Sale;
import com.smartgrocery.entity.SaleItem;
import com.smartgrocery.entity.StockMovement;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.PartyType;
import com.smartgrocery.enums.PaymentDirection;
import com.smartgrocery.enums.PaymentMethod;
import com.smartgrocery.enums.SaleStatus;
import com.smartgrocery.enums.StockMovementType;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.SaleMapper;
import com.smartgrocery.repository.CustomerRepository;
import com.smartgrocery.repository.PaymentAllocationRepository;
import com.smartgrocery.repository.PaymentRepository;
import com.smartgrocery.repository.ProductBatchRepository;
import com.smartgrocery.repository.ProductRepository;
import com.smartgrocery.repository.SaleRepository;
import com.smartgrocery.repository.StockMovementRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.SaleService;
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SaleServiceImpl implements SaleService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final SaleRepository saleRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductBatchRepository productBatchRepository;
    private final StockMovementRepository stockMovementRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final SaleMapper saleMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public SaleResponse createSale(SaleRequest request, Long actorUserId) {
        String idempotencyKey = request.idempotencyKey().trim();
        Optional<Sale> existingOpt = saleRepository.findByIdempotencyKeyWithDetails(idempotencyKey);
        if (existingOpt.isPresent()) {
            Sale existing = existingOpt.get();
            BigDecimal allocated = existing.getCustomer() != null
                    ? paymentAllocationRepository.sumAllocatedBySaleId(existing.getId())
                    : existing.getGrandTotal();
            return saleMapper.toResponse(existing, allocated);
        }

        User cashier = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + actorUserId));

        Customer customer = null;
        if (request.customerId() != null) {
            customer = customerRepository.findById(request.customerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found with id: " + request.customerId()));
            if (!customer.isActive()) {
                throw new BusinessRuleException(
                        "INACTIVE_CUSTOMER",
                        "Cannot create a sale for inactive customer '" + customer.getName() + "'."
                );
            }
        }

        LocalDate today = LocalDate.now();
        List<AllocatedSlice> allSlices = new ArrayList<>();
        Set<ProductBatch> touchedBatches = new LinkedHashSet<>();

        for (SaleItemRequest itemReq : request.items()) {
            List<AllocatedSlice> lineSlices = allocateItemSlices(itemReq, today, touchedBatches);
            BigDecimal lineGross = lineSlices.stream()
                    .map(AllocatedSlice::grossAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            BigDecimal lineDiscount = itemReq.discountAmount() != null
                    ? itemReq.discountAmount().setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            if (lineDiscount.compareTo(lineGross) > 0) {
                throw new BusinessRuleException(
                        "INVALID_DISCOUNT",
                        "Line discount (" + lineDiscount + ") cannot exceed item gross amount (" + lineGross + ")."
                );
            }

            distributeDiscountAcrossSlices(lineSlices, lineDiscount, false);
            allSlices.addAll(lineSlices);
        }

        BigDecimal subtotal = allSlices.stream()
                .map(AllocatedSlice::grossAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalItemDiscounts = allSlices.stream()
                .map(s -> s.itemDiscount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal invoiceDiscount = request.discountAmount() != null
                ? request.discountAmount().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        BigDecimal netBeforeInvoiceDiscount = subtotal.subtract(totalItemDiscounts);
        if (invoiceDiscount.compareTo(netBeforeInvoiceDiscount) > 0) {
            throw new BusinessRuleException(
                    "INVALID_DISCOUNT",
                    "Invoice discount (" + invoiceDiscount + ") exceeds remaining net total (" + netBeforeInvoiceDiscount + ")."
            );
        }

        if (invoiceDiscount.compareTo(BigDecimal.ZERO) > 0) {
            distributeDiscountAcrossSlices(allSlices, invoiceDiscount, true);
        }

        Sale sale = Sale.builder()
                .invoiceNumber(generateInvoiceNumber())
                .idempotencyKey(idempotencyKey)
                .customer(customer)
                .cashier(cashier)
                .subtotal(subtotal)
                .saleStatus(SaleStatus.COMPLETED)
                .build();

        BigDecimal totalDiscount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalTax = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal grandTotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (AllocatedSlice slice : allSlices) {
            BigDecimal sliceDiscount = slice.itemDiscount.add(slice.invoiceDiscountShare).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = slice.grossAmount().subtract(sliceDiscount).setScale(2, RoundingMode.HALF_UP);
            BigDecimal taxRate = resolveEffectiveTaxRate(slice.product);
            BigDecimal taxAmount = calculateInclusiveTax(lineTotal, taxRate);

            totalDiscount = totalDiscount.add(sliceDiscount);
            totalTax = totalTax.add(taxAmount);
            grandTotal = grandTotal.add(lineTotal);

            SaleItem saleItem = SaleItem.builder()
                    .productBatch(slice.batch)
                    .quantity(slice.quantity)
                    .unitMrp(slice.batch.getMrp())
                    .unitSellingPrice(slice.batch.getSellingPrice())
                    .unitCostSnapshot(slice.batch.getPurchaseCost())
                    .taxRateSnapshot(taxRate)
                    .discountAmount(sliceDiscount)
                    .taxAmount(taxAmount)
                    .lineTotal(lineTotal)
                    .build();
            sale.addItem(saleItem);
        }

        sale.setDiscountAmount(totalDiscount.setScale(2, RoundingMode.HALF_UP));
        sale.setTaxAmount(totalTax.setScale(2, RoundingMode.HALF_UP));
        sale.setGrandTotal(grandTotal.setScale(2, RoundingMode.HALF_UP));

        BigDecimal effectivePaid = request.paidAmount() != null
                ? request.paidAmount().setScale(2, RoundingMode.HALF_UP)
                : sale.getGrandTotal();

        if (effectivePaid.compareTo(sale.getGrandTotal()) > 0) {
            throw new BusinessRuleException(
                    "OVERPAYMENT_NOT_ALLOWED",
                    "Paid amount (" + effectivePaid + ") cannot exceed grand total (" + sale.getGrandTotal() + ")."
            );
        }

        if (customer == null) {
            if (effectivePaid.compareTo(sale.getGrandTotal()) < 0
                    || request.paymentMethod() == PaymentMethod.CREDIT_ADJUSTMENT) {
                throw new BusinessRuleException(
                        "CREDIT_NOT_ALLOWED_FOR_WALK_IN",
                        "Walk-in customers cannot purchase on credit or partial payment. Full payment is required."
                );
            }
        } else if (effectivePaid.compareTo(BigDecimal.ZERO) > 0
                && request.paymentMethod() == PaymentMethod.CREDIT_ADJUSTMENT) {
            throw new BusinessRuleException(
                    "INVALID_PAYMENT_METHOD",
                    "Use CASH, UPI, or BANK_TRANSFER for checkout payments."
            );
        }

        for (ProductBatch batch : touchedBatches) {
            productBatchRepository.save(batch);
        }

        Sale savedSale = saleRepository.save(sale);

        for (SaleItem item : savedSale.getItems()) {
            ProductBatch batch = item.getProductBatch();
            StockMovement movement = StockMovement.builder()
                    .productBatch(batch)
                    .movementType(StockMovementType.SALE)
                    .quantityDelta(-item.getQuantity())
                    .balanceAfter(batch.getAvailableQuantity())
                    .referenceType("SALE")
                    .referenceId(savedSale.getId())
                    .remarks("Invoice " + savedSale.getInvoiceNumber())
                    .performedBy(cashier)
                    .build();
            stockMovementRepository.save(movement);
        }

        if (customer != null && effectivePaid.compareTo(BigDecimal.ZERO) > 0) {
            PaymentMethod method = request.paymentMethod() != null ? request.paymentMethod() : PaymentMethod.CASH;
            Payment payment = Payment.builder()
                    .partyType(PartyType.CUSTOMER)
                    .direction(PaymentDirection.INBOUND)
                    .customer(customer)
                    .amount(effectivePaid)
                    .paymentMethod(method)
                    .transactionReference(trimOrNull(request.paymentReference()))
                    .notes("Checkout payment for " + savedSale.getInvoiceNumber())
                    .recordedBy(cashier)
                    .build();
            Payment savedPayment = paymentRepository.save(payment);

            PaymentAllocation allocation = PaymentAllocation.builder()
                    .payment(savedPayment)
                    .sale(savedSale)
                    .allocatedAmount(effectivePaid)
                    .build();
            paymentAllocationRepository.save(allocation);
        }

        auditLogService.record(
                actorUserId,
                "SALE_COMPLETED",
                "Sale",
                savedSale.getId(),
                "Completed sale " + savedSale.getInvoiceNumber() + " grandTotal=" + savedSale.getGrandTotal()
                        + " paid=" + effectivePaid
        );

        return saleMapper.toResponse(savedSale, effectivePaid);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SaleResponse> listSales(
            Long customerId,
            Long cashierId,
            SaleStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            String search,
            Pageable pageable
    ) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BusinessRuleException("INVALID_DATE_RANGE", "From date cannot be after to date.");
        }

        ZoneId zone = ZoneId.systemDefault();
        Instant fromInstant = fromDate != null ? fromDate.atStartOfDay(zone).toInstant() : null;
        Instant toInstant = toDate != null ? toDate.plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1) : null;
        String trimmedSearch = StringUtils.hasText(search) ? search.trim() : null;

        Page<Sale> page = saleRepository.searchSales(
                customerId, cashierId, status, fromInstant, toInstant, trimmedSearch, pageable
        );
        if (page.isEmpty()) {
            return page.map(s -> saleMapper.toResponse(s, BigDecimal.ZERO));
        }

        List<Long> saleIds = page.getContent().stream().map(Sale::getId).toList();
        Map<Long, Sale> hydrated = saleRepository.findAllWithDetailsByIdIn(saleIds).stream()
                .collect(Collectors.toMap(Sale::getId, Function.identity()));

        Map<Long, BigDecimal> paidMap = new HashMap<>();
        for (Object[] row : paymentAllocationRepository.sumAllocatedBySaleIds(saleIds)) {
            paidMap.put((Long) row[0], (BigDecimal) row[1]);
        }

        return page.map(s -> {
            Sale full = hydrated.getOrDefault(s.getId(), s);
            BigDecimal paid = paidMap.getOrDefault(s.getId(), BigDecimal.ZERO);
            return saleMapper.toResponse(full, paid);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public SaleResponse getSaleById(Long id) {
        Sale sale = saleRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sale not found with id: " + id));
        BigDecimal paid = sale.getCustomer() != null
                ? paymentAllocationRepository.sumAllocatedBySaleId(sale.getId())
                : sale.getGrandTotal();
        return saleMapper.toResponse(sale, paid);
    }

    @Override
    @Transactional(readOnly = true)
    public SaleResponse getSaleByInvoiceNumber(String invoiceNumber) {
        String normalized = invoiceNumber != null ? invoiceNumber.trim() : "";
        Sale sale = saleRepository.findByInvoiceNumberWithDetails(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Sale not found with invoice number: " + normalized));
        BigDecimal paid = sale.getCustomer() != null
                ? paymentAllocationRepository.sumAllocatedBySaleId(sale.getId())
                : sale.getGrandTotal();
        return saleMapper.toResponse(sale, paid);
    }

    private List<AllocatedSlice> allocateItemSlices(
            SaleItemRequest itemReq,
            LocalDate today,
            Set<ProductBatch> touchedBatches
    ) {
        if (itemReq.batchId() != null) {
            ProductBatch batch = productBatchRepository.findByIdForUpdate(itemReq.batchId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Product batch not found with id: " + itemReq.batchId()));
            if (itemReq.productId() != null && !batch.getProduct().getId().equals(itemReq.productId())) {
                throw new BusinessRuleException(
                        "BATCH_PRODUCT_MISMATCH",
                        "Batch id " + itemReq.batchId() + " does not belong to product id " + itemReq.productId()
                );
            }
            return allocateSingleBatch(batch, itemReq.quantity(), today, touchedBatches);
        }

        if (StringUtils.hasText(itemReq.qrToken())) {
            ProductBatch batch = productBatchRepository.findByQrTokenForUpdate(itemReq.qrToken().trim())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "No product batch found for QR token: " + itemReq.qrToken().trim()));
            return allocateSingleBatch(batch, itemReq.quantity(), today, touchedBatches);
        }

        Product product = resolveProduct(itemReq);
        if (!product.isActive()) {
            throw new BusinessRuleException(
                    "INACTIVE_PRODUCT",
                    "Cannot sell inactive product '" + product.getName() + "'."
            );
        }

        List<ProductBatch> fefoBatches = productBatchRepository.findEligibleFefoBatchesForUpdate(product.getId(), today);
        int totalAvailable = fefoBatches.stream().mapToInt(ProductBatch::getAvailableQuantity).sum();
        if (totalAvailable < itemReq.quantity()) {
            throw new BusinessRuleException(
                    "INSUFFICIENT_STOCK",
                    "Insufficient sellable stock for '" + product.getName() + "'. Requested: "
                            + itemReq.quantity() + ", Available: " + totalAvailable
            );
        }

        List<AllocatedSlice> slices = new ArrayList<>();
        int remaining = itemReq.quantity();
        for (ProductBatch batch : fefoBatches) {
            if (remaining <= 0) {
                break;
            }
            int avail = batch.getAvailableQuantity();
            if (avail <= 0) {
                continue;
            }
            int take = Math.min(avail, remaining);
            batch.setAvailableQuantity(avail - take);
            touchedBatches.add(batch);
            slices.add(new AllocatedSlice(batch, product, take));
            remaining -= take;
        }

        return slices;
    }

    private List<AllocatedSlice> allocateSingleBatch(
            ProductBatch batch,
            int requestedQty,
            LocalDate today,
            Set<ProductBatch> touchedBatches
    ) {
        Product product = batch.getProduct();
        if (!product.isActive() || !batch.isActive()) {
            throw new BusinessRuleException(
                    "INACTIVE_BATCH_OR_PRODUCT",
                    "Cannot sell inactive product or batch (lot '" + batch.getLotNumber() + "')."
            );
        }
        if (!batch.getExpiryDate().isAfter(today)) {
            throw new BusinessRuleException(
                    "EXPIRED_BATCH_NOT_ALLOWED",
                    "Batch lot '" + batch.getLotNumber() + "' is expired and cannot be billed."
            );
        }
        if (batch.getAvailableQuantity() < requestedQty) {
            throw new BusinessRuleException(
                    "INSUFFICIENT_STOCK",
                    "Insufficient stock in batch lot '" + batch.getLotNumber()
                            + "'. Requested: " + requestedQty + ", Available: " + batch.getAvailableQuantity()
            );
        }
        batch.setAvailableQuantity(batch.getAvailableQuantity() - requestedQty);
        touchedBatches.add(batch);
        return List.of(new AllocatedSlice(batch, product, requestedQty));
    }

    private Product resolveProduct(SaleItemRequest itemReq) {
        if (itemReq.productId() != null) {
            return productRepository.findByIdWithCategory(itemReq.productId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + itemReq.productId()));
        }
        if (StringUtils.hasText(itemReq.barcode())) {
            String barcode = itemReq.barcode().trim();
            return productRepository.findByBarcodeWithCategory(barcode)
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found with barcode: " + barcode));
        }
        throw new BusinessRuleException(
                "INVALID_SALE_ITEM",
                "Each sale item must identify a product via barcode, productId, qrToken, or batchId."
        );
    }

    private void distributeDiscountAcrossSlices(
            List<AllocatedSlice> slices,
            BigDecimal totalDiscount,
            boolean invoiceLevel
    ) {
        if (totalDiscount.compareTo(BigDecimal.ZERO) <= 0 || slices.isEmpty()) {
            return;
        }

        List<AllocatedSlice> eligible = slices.stream()
                .filter(s -> (invoiceLevel ? s.netAfterItemDiscount() : s.grossAmount()).compareTo(BigDecimal.ZERO) > 0)
                .toList();
        if (eligible.isEmpty()) {
            return;
        }

        BigDecimal baseSum = eligible.stream()
                .map(s -> invoiceLevel ? s.netAfterItemDiscount() : s.grossAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal allocatedSoFar = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (int i = 0; i < eligible.size(); i++) {
            AllocatedSlice slice = eligible.get(i);
            BigDecimal share;
            if (i == eligible.size() - 1) {
                share = totalDiscount.subtract(allocatedSoFar).setScale(2, RoundingMode.HALF_UP);
            } else {
                BigDecimal sliceBase = invoiceLevel ? slice.netAfterItemDiscount() : slice.grossAmount();
                share = totalDiscount.multiply(sliceBase)
                        .divide(baseSum, 2, RoundingMode.HALF_UP);
                allocatedSoFar = allocatedSoFar.add(share);
            }
            if (invoiceLevel) {
                slice.invoiceDiscountShare = slice.invoiceDiscountShare.add(share);
            } else {
                slice.itemDiscount = slice.itemDiscount.add(share);
            }
        }
    }

    private BigDecimal resolveEffectiveTaxRate(Product product) {
        if (product.getTaxRate() != null) {
            return product.getTaxRate().setScale(2, RoundingMode.HALF_UP);
        }
        if (product.getCategory() != null && product.getCategory().getDefaultTaxRate() != null) {
            return product.getCategory().getDefaultTaxRate().setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateInclusiveTax(BigDecimal inclusiveTotal, BigDecimal taxRatePercent) {
        if (inclusiveTotal.compareTo(BigDecimal.ZERO) <= 0 || taxRatePercent.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal denominator = HUNDRED.add(taxRatePercent);
        return inclusiveTotal.multiply(taxRatePercent).divide(denominator, 2, RoundingMode.HALF_UP);
    }

    private String generateInvoiceNumber() {
        String datePart = DateTimeFormatter.BASIC_ISO_DATE.format(LocalDate.now());
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        return "INV-" + datePart + "-" + suffix;
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static final class AllocatedSlice {
        private final ProductBatch batch;
        private final Product product;
        private final int quantity;
        private BigDecimal itemDiscount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        private BigDecimal invoiceDiscountShare = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        private AllocatedSlice(ProductBatch batch, Product product, int quantity) {
            this.batch = batch;
            this.product = product;
            this.quantity = quantity;
        }

        private BigDecimal grossAmount() {
            return batch.getSellingPrice()
                    .multiply(BigDecimal.valueOf(quantity))
                    .setScale(2, RoundingMode.HALF_UP);
        }

        private BigDecimal netAfterItemDiscount() {
            return grossAmount().subtract(itemDiscount).setScale(2, RoundingMode.HALF_UP);
        }
    }
}
