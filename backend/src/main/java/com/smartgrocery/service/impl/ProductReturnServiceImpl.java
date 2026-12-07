package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.ProductReturnRequest;
import com.smartgrocery.dto.request.ReturnItemRequest;
import com.smartgrocery.dto.response.ProductReturnResponse;
import com.smartgrocery.entity.Payment;
import com.smartgrocery.entity.PaymentAllocation;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.ProductReturn;
import com.smartgrocery.entity.ReturnItem;
import com.smartgrocery.entity.Sale;
import com.smartgrocery.entity.SaleItem;
import com.smartgrocery.entity.StockMovement;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.PartyType;
import com.smartgrocery.enums.PaymentDirection;
import com.smartgrocery.enums.PaymentMethod;
import com.smartgrocery.enums.ReturnCondition;
import com.smartgrocery.enums.ReturnStatus;
import com.smartgrocery.enums.SaleStatus;
import com.smartgrocery.enums.StockMovementType;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.ProductReturnMapper;
import com.smartgrocery.repository.PaymentAllocationRepository;
import com.smartgrocery.repository.PaymentRepository;
import com.smartgrocery.repository.ProductBatchRepository;
import com.smartgrocery.repository.ProductReturnRepository;
import com.smartgrocery.repository.ReturnItemRepository;
import com.smartgrocery.repository.SaleRepository;
import com.smartgrocery.repository.StockMovementRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.ProductReturnService;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductReturnServiceImpl implements ProductReturnService {

    private final ProductReturnRepository productReturnRepository;
    private final ReturnItemRepository returnItemRepository;
    private final SaleRepository saleRepository;
    private final ProductBatchRepository productBatchRepository;
    private final StockMovementRepository stockMovementRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final UserRepository userRepository;
    private final ProductReturnMapper productReturnMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public ProductReturnResponse processReturn(ProductReturnRequest request, Long actorUserId) {
        Sale sale = saleRepository.findByIdWithDetails(request.saleId())
                .orElseThrow(() -> new ResourceNotFoundException("Sale not found with id: " + request.saleId()));

        if (sale.getSaleStatus() == SaleStatus.FULLY_RETURNED) {
            throw new BusinessRuleException(
                    "SALE_ALREADY_FULLY_RETURNED",
                    "Invoice " + sale.getInvoiceNumber() + " has already been fully returned."
            );
        }

        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + actorUserId));

        Map<Long, SaleItem> saleItemById = sale.getItems().stream()
                .collect(Collectors.toMap(SaleItem::getId, Function.identity()));

        Map<Long, Integer> alreadyReturnedQty = new HashMap<>();
        for (Object[] row : returnItemRepository.sumReturnedQuantityBySaleId(sale.getId())) {
            alreadyReturnedQty.put((Long) row[0], ((Number) row[1]).intValue());
        }

        Map<Long, BigDecimal> alreadyRefundedAmt = new HashMap<>();
        for (Object[] row : returnItemRepository.sumRefundedAmountBySaleId(sale.getId())) {
            alreadyRefundedAmt.put((Long) row[0], (BigDecimal) row[1]);
        }

        LocalDate today = LocalDate.now();
        Set<Long> seenSaleItemIds = new HashSet<>();
        List<PendingReturnLine> pendingLines = new ArrayList<>();
        BigDecimal totalRefund = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (ReturnItemRequest itemReq : request.items()) {
            if (!seenSaleItemIds.add(itemReq.saleItemId())) {
                throw new BusinessRuleException(
                        "DUPLICATE_RETURN_ITEM",
                        "Duplicate saleItemId " + itemReq.saleItemId() + " in the same return request."
                );
            }

            SaleItem saleItem = saleItemById.get(itemReq.saleItemId());
            if (saleItem == null) {
                throw new BusinessRuleException(
                        "SALE_ITEM_MISMATCH",
                        "Sale item id " + itemReq.saleItemId() + " does not belong to invoice " + sale.getInvoiceNumber()
                );
            }

            int prevQty = alreadyReturnedQty.getOrDefault(saleItem.getId(), 0);
            int remainingQty = saleItem.getQuantity() - prevQty;
            if (itemReq.quantity() > remainingQty) {
                throw new BusinessRuleException(
                        "RETURN_QUANTITY_EXCEEDS_PURCHASED",
                        "Cannot return " + itemReq.quantity() + " units for item id " + saleItem.getId()
                                + ". Remaining returnable quantity: " + remainingQty
                );
            }

            ProductBatch lockedBatch = productBatchRepository.findByIdForUpdate(saleItem.getProductBatch().getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Product batch not found with id: " + saleItem.getProductBatch().getId()));

            if (itemReq.condition() == ReturnCondition.RESELLABLE && !lockedBatch.getExpiryDate().isAfter(today)) {
                throw new BusinessRuleException(
                        "EXPIRED_BATCH_NOT_RESELLABLE",
                        "Batch lot '" + lockedBatch.getLotNumber()
                                + "' is expired and cannot be returned as RESELLABLE."
                );
            }

            BigDecimal prevRefund = alreadyRefundedAmt.getOrDefault(saleItem.getId(), BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineRefund;
            if (itemReq.quantity() == remainingQty) {
                lineRefund = saleItem.getLineTotal().subtract(prevRefund).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            } else {
                lineRefund = saleItem.getLineTotal()
                        .multiply(BigDecimal.valueOf(itemReq.quantity()))
                        .divide(BigDecimal.valueOf(saleItem.getQuantity()), 2, RoundingMode.HALF_UP);
                BigDecimal maxAllowed = saleItem.getLineTotal().subtract(prevRefund).max(BigDecimal.ZERO);
                lineRefund = lineRefund.min(maxAllowed);
            }

            totalRefund = totalRefund.add(lineRefund);
            pendingLines.add(new PendingReturnLine(saleItem, lockedBatch, itemReq.quantity(), itemReq.condition(), lineRefund));
            alreadyReturnedQty.put(saleItem.getId(), prevQty + itemReq.quantity());
        }

        ProductReturn productReturn = ProductReturn.builder()
                .returnNumber(generateReturnNumber())
                .sale(sale)
                .processedBy(actor)
                .totalRefundAmount(totalRefund.setScale(2, RoundingMode.HALF_UP))
                .reason(request.reason().trim())
                .status(ReturnStatus.COMPLETED)
                .build();

        for (PendingReturnLine line : pendingLines) {
            ReturnItem returnItem = ReturnItem.builder()
                    .saleItem(line.saleItem)
                    .quantity(line.quantity)
                    .itemCondition(line.condition)
                    .refundAmount(line.refundAmount)
                    .build();
            productReturn.addItem(returnItem);

            ProductBatch batch = line.batch;
            batch.setReturnedQuantity(batch.getReturnedQuantity() + line.quantity);
            if (line.condition == ReturnCondition.RESELLABLE) {
                batch.setAvailableQuantity(batch.getAvailableQuantity() + line.quantity);
                batch.setActive(true);
            } else if (line.condition == ReturnCondition.DAMAGED) {
                batch.setDamagedQuantity(batch.getDamagedQuantity() + line.quantity);
            } else {
                batch.setExpiredQuantity(batch.getExpiredQuantity() + line.quantity);
            }
            productBatchRepository.save(batch);
        }

        boolean allItemsReturned = sale.getItems().stream()
                .allMatch(si -> alreadyReturnedQty.getOrDefault(si.getId(), 0) >= si.getQuantity());
        sale.setSaleStatus(allItemsReturned ? SaleStatus.FULLY_RETURNED : SaleStatus.PARTIALLY_RETURNED);
        saleRepository.save(sale);

        ProductReturn savedReturn = productReturnRepository.save(productReturn);

        for (PendingReturnLine line : pendingLines) {
            StockMovementType smType = switch (line.condition) {
                case RESELLABLE -> StockMovementType.RETURN_RESELLABLE;
                case DAMAGED -> StockMovementType.RETURN_DAMAGED;
                case EXPIRED -> StockMovementType.RETURN_EXPIRED;
            };
            int delta = line.condition == ReturnCondition.RESELLABLE ? line.quantity : 0;
            StockMovement movement = StockMovement.builder()
                    .productBatch(line.batch)
                    .movementType(smType)
                    .quantityDelta(delta)
                    .balanceAfter(line.batch.getAvailableQuantity())
                    .referenceType("RETURN")
                    .referenceId(savedReturn.getId())
                    .remarks("Return " + savedReturn.getReturnNumber() + " (" + line.condition + ")")
                    .performedBy(actor)
                    .build();
            stockMovementRepository.save(movement);
        }

        boolean cashRefund = Boolean.TRUE.equals(request.issueCashRefund());
        if (cashRefund && sale.getCustomer() != null && totalRefund.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal netPaidOnSale = paymentAllocationRepository.sumAllocatedBySaleId(sale.getId())
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal cashRefundAmount = totalRefund.min(netPaidOnSale).max(BigDecimal.ZERO);

            if (cashRefundAmount.compareTo(BigDecimal.ZERO) > 0) {
                PaymentMethod method = request.refundMethod() != null ? request.refundMethod() : PaymentMethod.CASH;
                if (method == PaymentMethod.CREDIT_ADJUSTMENT) {
                    throw new BusinessRuleException(
                            "INVALID_PAYMENT_METHOD",
                            "Use CASH, UPI, or BANK_TRANSFER when issuing a cash refund."
                    );
                }

                Payment outboundRefund = Payment.builder()
                        .partyType(PartyType.CUSTOMER)
                        .direction(PaymentDirection.OUTBOUND)
                        .customer(sale.getCustomer())
                        .amount(cashRefundAmount)
                        .paymentMethod(method)
                        .transactionReference(trimOrNull(request.refundReference()))
                        .notes("Refund for " + savedReturn.getReturnNumber() + " on " + sale.getInvoiceNumber())
                        .recordedBy(actor)
                        .build();
                Payment savedPayment = paymentRepository.save(outboundRefund);

                PaymentAllocation allocation = PaymentAllocation.builder()
                        .payment(savedPayment)
                        .sale(sale)
                        .allocatedAmount(cashRefundAmount)
                        .build();
                paymentAllocationRepository.save(allocation);
            }
        }

        auditLogService.record(
                actorUserId,
                "RETURN_PROCESSED",
                "ProductReturn",
                savedReturn.getId(),
                "Processed return " + savedReturn.getReturnNumber()
                        + " for invoice " + sale.getInvoiceNumber()
                        + " refund=" + savedReturn.getTotalRefundAmount()
        );

        return productReturnMapper.toResponse(savedReturn);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductReturnResponse> listReturns(
            Long saleId,
            Long customerId,
            ReturnStatus status,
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

        Page<ProductReturn> page = productReturnRepository.searchReturns(
                saleId, customerId, status, fromInstant, toInstant, trimmedSearch, pageable
        );
        if (page.isEmpty()) {
            return page.map(productReturnMapper::toResponse);
        }

        List<Long> ids = page.getContent().stream().map(ProductReturn::getId).toList();
        Map<Long, ProductReturn> hydrated = productReturnRepository.findAllWithDetailsByIdIn(ids).stream()
                .collect(Collectors.toMap(ProductReturn::getId, Function.identity()));

        return page.map(r -> productReturnMapper.toResponse(hydrated.getOrDefault(r.getId(), r)));
    }

    @Override
    @Transactional(readOnly = true)
    public ProductReturnResponse getReturnById(Long id) {
        ProductReturn productReturn = productReturnRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product return not found with id: " + id));
        return productReturnMapper.toResponse(productReturn);
    }

    private String generateReturnNumber() {
        String datePart = DateTimeFormatter.BASIC_ISO_DATE.format(LocalDate.now());
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        return "RET-" + datePart + "-" + suffix;
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private record PendingReturnLine(
            SaleItem saleItem,
            ProductBatch batch,
            int quantity,
            ReturnCondition condition,
            BigDecimal refundAmount
    ) {
    }
}
