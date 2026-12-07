package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.ProductBatchRequest;
import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.StockMovement;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.StockMovementType;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.ProductBatchMapper;
import com.smartgrocery.repository.ProductBatchRepository;
import com.smartgrocery.repository.ProductRepository;
import com.smartgrocery.repository.StockMovementRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.ProductBatchService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProductBatchServiceImpl implements ProductBatchService {

    private final ProductBatchRepository productBatchRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final StockMovementRepository stockMovementRepository;
    private final ProductBatchMapper productBatchMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public ProductBatchResponse createBatch(ProductBatchRequest request, Long actorUserId) {
        Product product = productRepository.findByIdWithCategory(request.productId())
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + request.productId()));

        if (!product.isActive()) {
            throw new BusinessRuleException(
                    "INACTIVE_PRODUCT",
                    "Cannot create a batch for inactive product '" + product.getName() + "'."
            );
        }

        LocalDate today = LocalDate.now();
        if (!request.expiryDate().isAfter(today)) {
            throw new BusinessRuleException(
                    "EXPIRED_BATCH_NOT_ALLOWED",
                    "Expiry date must be in the future when registering sellable stock."
            );
        }

        if (request.manufacturingDate() != null && !request.manufacturingDate().isBefore(request.expiryDate())) {
            throw new BusinessRuleException(
                    "INVALID_DATE_RANGE",
                    "Manufacturing date must be strictly before expiry date."
            );
        }

        BigDecimal mrp = request.mrp().setScale(2, RoundingMode.HALF_UP);
        BigDecimal sellingPrice = request.sellingPrice() != null
                ? request.sellingPrice().setScale(2, RoundingMode.HALF_UP)
                : mrp;
        BigDecimal purchaseCost = request.purchaseCost().setScale(2, RoundingMode.HALF_UP);

        if (sellingPrice.compareTo(mrp) > 0) {
            throw new BusinessRuleException(
                    "SELLING_PRICE_EXCEEDS_MRP",
                    "Selling price (" + sellingPrice + ") cannot exceed MRP (" + mrp + ")."
            );
        }

        String lotNumber = request.lotNumber().trim();
        if (productBatchRepository.existsByProductIdAndLotNumberIgnoreCaseAndExpiryDate(
                product.getId(), lotNumber, request.expiryDate())) {
            throw new DuplicateResourceException(
                    "Batch with lot '" + lotNumber + "' and expiry '" + request.expiryDate() + "' already exists for this product."
            );
        }

        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + actorUserId));

        ProductBatch batch = ProductBatch.builder()
                .product(product)
                .lotNumber(lotNumber)
                .manufacturingDate(request.manufacturingDate())
                .expiryDate(request.expiryDate())
                .mrp(mrp)
                .sellingPrice(sellingPrice)
                .purchaseCost(purchaseCost)
                .receivedQuantity(request.receivedQuantity())
                .availableQuantity(request.receivedQuantity())
                .qrToken(UUID.randomUUID().toString())
                .active(true)
                .build();

        ProductBatch saved = productBatchRepository.save(batch);

        StockMovement intakeLedger = StockMovement.builder()
                .productBatch(saved)
                .movementType(StockMovementType.PURCHASE)
                .quantityDelta(saved.getReceivedQuantity())
                .balanceAfter(saved.getAvailableQuantity())
                .referenceType("BATCH_INTAKE")
                .referenceId(saved.getId())
                .remarks(StringUtils.hasText(request.remarks()) ? request.remarks().trim() : "Initial batch registration")
                .performedBy(actor)
                .build();
        stockMovementRepository.save(intakeLedger);

        auditLogService.record(
                actorUserId,
                "BATCH_CREATED",
                "ProductBatch",
                saved.getId(),
                "Created batch lot='" + saved.getLotNumber() + "' qty=" + saved.getReceivedQuantity()
                        + " for productId=" + product.getId()
        );

        return productBatchMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductBatchResponse> listBatches(Long productId, Integer expiringDays, Boolean active, Pageable pageable) {
        LocalDate expiringBefore = expiringDays != null ? LocalDate.now().plusDays(expiringDays) : null;
        return productBatchRepository.searchBatches(productId, expiringBefore, active, pageable)
                .map(productBatchMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductBatchResponse getBatchById(Long id) {
        ProductBatch batch = productBatchRepository.findByIdWithProduct(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product batch not found with id: " + id));
        return productBatchMapper.toResponse(batch);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductBatchResponse getBatchByQrToken(String qrToken) {
        String normalized = qrToken != null ? qrToken.trim() : "";
        ProductBatch batch = productBatchRepository.findByQrTokenWithProduct(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("No product batch found for QR token: " + normalized));
        return productBatchMapper.toResponse(batch);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductBatchResponse> getEligibleFefoBatches(Long productId) {
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Product not found with id: " + productId);
        }
        return productBatchRepository.findEligibleFefoBatches(productId, LocalDate.now()).stream()
                .map(productBatchMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public ProductBatchResponse updateBatchStatus(Long id, boolean active, Long actorUserId) {
        ProductBatch batch = productBatchRepository.findByIdWithProduct(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product batch not found with id: " + id));

        batch.setActive(active);
        ProductBatch saved = productBatchRepository.save(batch);

        auditLogService.record(
                actorUserId,
                active ? "BATCH_ACTIVATED" : "BATCH_DEACTIVATED",
                "ProductBatch",
                saved.getId(),
                "Updated batch active status to " + active
        );

        return productBatchMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public ProductBatchResponse regenerateQrToken(Long id, Long actorUserId) {
        ProductBatch batch = productBatchRepository.findByIdWithProduct(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product batch not found with id: " + id));

        batch.setQrToken(UUID.randomUUID().toString());
        ProductBatch saved = productBatchRepository.save(batch);

        auditLogService.record(
                actorUserId,
                "BATCH_QR_REGENERATED",
                "ProductBatch",
                saved.getId(),
                "Regenerated QR token for lot='" + saved.getLotNumber() + "'"
        );

        return productBatchMapper.toResponse(saved);
    }
}
