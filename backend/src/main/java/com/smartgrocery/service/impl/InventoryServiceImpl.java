package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.StockAdjustmentRequest;
import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.dto.response.ProductStockSummaryResponse;
import com.smartgrocery.dto.response.StockMovementResponse;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.StockMovement;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.StockAdjustmentType;
import com.smartgrocery.enums.StockMovementType;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.ProductBatchMapper;
import com.smartgrocery.mapper.StockMovementMapper;
import com.smartgrocery.repository.ProductBatchRepository;
import com.smartgrocery.repository.ProductRepository;
import com.smartgrocery.repository.StockMovementRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.InventoryService;
import com.smartgrocery.service.StoreSettingService;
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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InventoryServiceImpl implements InventoryService {

    private final ProductRepository productRepository;
    private final ProductBatchRepository productBatchRepository;
    private final StockMovementRepository stockMovementRepository;
    private final UserRepository userRepository;
    private final StoreSettingService storeSettingService;
    private final ProductBatchMapper productBatchMapper;
    private final StockMovementMapper stockMovementMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public Page<ProductStockSummaryResponse> getStockSummary(
            String search,
            Long categoryId,
            Boolean activeOnly,
            Pageable pageable
    ) {
        String trimmedSearch = StringUtils.hasText(search) ? search.trim() : null;
        Page<Product> productPage = productRepository.searchProducts(trimmedSearch, categoryId, activeOnly, pageable);

        if (productPage.isEmpty()) {
            return productPage.map(p -> buildSummary(p, List.of(), LocalDate.now()));
        }

        List<Long> productIds = productPage.getContent().stream().map(Product::getId).toList();
        Map<Long, List<ProductBatch>> batchesByProductId = productBatchRepository.findByProductIdIn(productIds).stream()
                .collect(Collectors.groupingBy(b -> b.getProduct().getId()));

        LocalDate today = LocalDate.now();
        return productPage.map(p -> buildSummary(p, batchesByProductId.getOrDefault(p.getId(), List.of()), today));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductStockSummaryResponse> getLowStockAlerts() {
        LocalDate today = LocalDate.now();
        List<Product> activeProducts = productRepository.findAllActiveWithCategory();
        Map<Long, List<ProductBatch>> activeBatchesByProduct = productBatchRepository.findAllActiveWithStock().stream()
                .collect(Collectors.groupingBy(b -> b.getProduct().getId()));

        return activeProducts.stream()
                .map(product -> buildSummary(
                        product,
                        activeBatchesByProduct.getOrDefault(product.getId(), List.of()),
                        today
                ))
                .filter(ProductStockSummaryResponse::lowStock)
                .sorted(Comparator.comparingInt(ProductStockSummaryResponse::totalAvailableQuantity)
                        .thenComparing(ProductStockSummaryResponse::productName))
                .toList();
    }

    @Override
    @Transactional
    public List<ProductBatchResponse> getNearExpiryAlerts(Integer days) {
        int effectiveDays = days != null ? days : storeSettingService.getSettings().nearExpiryDays();
        if (effectiveDays < 1 || effectiveDays > 365) {
            throw new BusinessRuleException(
                    "INVALID_ALERT_WINDOW",
                    "Near-expiry alert window must be between 1 and 365 days."
            );
        }

        LocalDate today = LocalDate.now();
        LocalDate cutoff = today.plusDays(effectiveDays);
        return productBatchRepository.findNearExpiryBatches(today, cutoff).stream()
                .map(batch -> productBatchMapper.toResponse(batch, effectiveDays))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductBatchResponse> getExpiredStockAlerts() {
        return productBatchRepository.findExpiredBatchesWithStock(LocalDate.now()).stream()
                .map(productBatchMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public StockMovementResponse adjustStock(StockAdjustmentRequest request, Long actorUserId) {
        ProductBatch batch = productBatchRepository.findByIdWithProduct(request.batchId())
                .orElseThrow(() -> new ResourceNotFoundException("Product batch not found with id: " + request.batchId()));

        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + actorUserId));

        int qty = request.quantity();
        StockMovementType movementType;
        int quantityDelta;

        switch (request.adjustmentType()) {
            case DAMAGE -> {
                ensureSufficientAvailableStock(batch, qty);
                batch.setAvailableQuantity(batch.getAvailableQuantity() - qty);
                batch.setDamagedQuantity(batch.getDamagedQuantity() + qty);
                movementType = StockMovementType.DAMAGE;
                quantityDelta = -qty;
            }
            case EXPIRY_WRITE_OFF -> {
                ensureSufficientAvailableStock(batch, qty);
                int remaining = batch.getAvailableQuantity() - qty;
                batch.setAvailableQuantity(remaining);
                batch.setExpiredQuantity(batch.getExpiredQuantity() + qty);
                if (remaining == 0) {
                    batch.setActive(false);
                }
                movementType = StockMovementType.EXPIRY_WRITE_OFF;
                quantityDelta = -qty;
            }
            case STOCK_OUT -> {
                ensureSufficientAvailableStock(batch, qty);
                batch.setAvailableQuantity(batch.getAvailableQuantity() - qty);
                movementType = StockMovementType.ADJUSTMENT;
                quantityDelta = -qty;
            }
            case STOCK_IN -> {
                if (!batch.getExpiryDate().isAfter(LocalDate.now())) {
                    throw new BusinessRuleException(
                            "EXPIRED_BATCH_NOT_ALLOWED",
                            "Cannot add sellable stock to an expired batch (lot '" + batch.getLotNumber() + "')."
                    );
                }
                batch.setAvailableQuantity(batch.getAvailableQuantity() + qty);
                batch.setActive(true);
                movementType = StockMovementType.ADJUSTMENT;
                quantityDelta = qty;
            }
            default -> throw new BusinessRuleException("UNSUPPORTED_ADJUSTMENT", "Unsupported adjustment type.");
        }

        ProductBatch savedBatch = productBatchRepository.save(batch);

        StockMovement movement = StockMovement.builder()
                .productBatch(savedBatch)
                .movementType(movementType)
                .quantityDelta(quantityDelta)
                .balanceAfter(savedBatch.getAvailableQuantity())
                .referenceType("MANUAL_" + request.adjustmentType().name())
                .referenceId(savedBatch.getId())
                .remarks(request.remarks().trim())
                .performedBy(actor)
                .build();

        StockMovement savedMovement = stockMovementRepository.save(movement);

        auditLogService.record(
                actorUserId,
                "STOCK_ADJUSTED",
                "ProductBatch",
                savedBatch.getId(),
                "Adjustment " + request.adjustmentType() + " qtyDelta=" + quantityDelta
                        + " balanceAfter=" + savedBatch.getAvailableQuantity()
        );

        return stockMovementMapper.toResponse(savedMovement);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockMovementResponse> listMovements(
            Long batchId,
            Long productId,
            StockMovementType movementType,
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

        return stockMovementRepository.searchMovements(
                        batchId, productId, movementType, fromInstant, toInstant, pageable
                )
                .map(stockMovementMapper::toResponse);
    }

    private void ensureSufficientAvailableStock(ProductBatch batch, int qty) {
        if (batch.getAvailableQuantity() < qty) {
            throw new BusinessRuleException(
                    "INSUFFICIENT_BATCH_STOCK",
                    "Requested quantity (" + qty + ") exceeds available stock ("
                            + batch.getAvailableQuantity() + ") for lot '" + batch.getLotNumber() + "'."
            );
        }
    }

    private ProductStockSummaryResponse buildSummary(Product product, List<ProductBatch> batches, LocalDate today) {
        int sellableQty = 0;
        int expiredQty = 0;
        int activeBatchCount = 0;
        BigDecimal valuation = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (ProductBatch batch : batches) {
            int avail = batch.getAvailableQuantity() != null ? batch.getAvailableQuantity() : 0;
            if (avail <= 0) {
                continue;
            }
            if (!batch.getExpiryDate().isAfter(today)) {
                expiredQty += avail;
            } else if (batch.isActive()) {
                sellableQty += avail;
                activeBatchCount++;
                valuation = valuation.add(
                        batch.getPurchaseCost().multiply(BigDecimal.valueOf(avail))
                );
            }
        }

        int threshold = product.getMinStockThreshold() != null ? product.getMinStockThreshold() : 0;
        return new ProductStockSummaryResponse(
                product.getId(),
                product.getName(),
                product.getBrand(),
                product.getBarcode(),
                product.getCategory().getId(),
                product.getCategory().getName(),
                product.getUnit(),
                threshold,
                sellableQty,
                expiredQty,
                activeBatchCount,
                sellableQty <= threshold,
                sellableQty == 0,
                valuation.setScale(2, RoundingMode.HALF_UP)
        );
    }
}
