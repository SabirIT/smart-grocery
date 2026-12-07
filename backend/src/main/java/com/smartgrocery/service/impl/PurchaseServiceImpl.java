package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.PurchaseItemRequest;
import com.smartgrocery.dto.request.PurchaseRequest;
import com.smartgrocery.dto.response.PurchaseResponse;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.Purchase;
import com.smartgrocery.entity.PurchaseItem;
import com.smartgrocery.entity.StockMovement;
import com.smartgrocery.entity.Supplier;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.PurchaseStatus;
import com.smartgrocery.enums.StockMovementType;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.PurchaseMapper;
import com.smartgrocery.repository.ProductBatchRepository;
import com.smartgrocery.repository.ProductRepository;
import com.smartgrocery.repository.PurchaseRepository;
import com.smartgrocery.repository.StockMovementRepository;
import com.smartgrocery.repository.SupplierRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.PurchaseService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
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
public class PurchaseServiceImpl implements PurchaseService {

    private final PurchaseRepository purchaseRepository;
    private final SupplierRepository supplierRepository;
    private final ProductRepository productRepository;
    private final ProductBatchRepository productBatchRepository;
    private final StockMovementRepository stockMovementRepository;
    private final UserRepository userRepository;
    private final PurchaseMapper purchaseMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public PurchaseResponse createPurchase(PurchaseRequest request, Long actorUserId) {
        Supplier supplier = supplierRepository.findById(request.supplierId())
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with id: " + request.supplierId()));

        if (!supplier.isActive()) {
            throw new BusinessRuleException(
                    "INACTIVE_SUPPLIER",
                    "Cannot record a purchase for inactive supplier '" + supplier.getName() + "'."
            );
        }

        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + actorUserId));

        boolean confirm = request.confirmImmediately() == null || request.confirmImmediately();
        PurchaseStatus targetStatus = confirm ? PurchaseStatus.CONFIRMED : PurchaseStatus.DRAFT;
        LocalDate today = LocalDate.now();

        Purchase purchase = Purchase.builder()
                .purchaseNumber(generatePurchaseNumber())
                .supplier(supplier)
                .supplierInvoiceNo(trimOrNull(request.supplierInvoiceNo()))
                .purchaseDate(request.purchaseDate())
                .totalAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                .status(targetStatus)
                .notes(trimOrNull(request.notes()))
                .createdBy(actor)
                .build();

        Set<Long> seenExistingBatchIds = new HashSet<>();
        Set<String> seenNewBatchKeys = new HashSet<>();
        BigDecimal totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (PurchaseItemRequest itemReq : request.items()) {
            BigDecimal unitCost = itemReq.unitCost().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = unitCost
                    .multiply(BigDecimal.valueOf(itemReq.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            totalAmount = totalAmount.add(lineTotal);

            ProductBatch batch = resolveOrCreateBatch(
                    itemReq,
                    unitCost,
                    confirm,
                    today,
                    seenExistingBatchIds,
                    seenNewBatchKeys
            );

            PurchaseItem purchaseItem = PurchaseItem.builder()
                    .productBatch(batch)
                    .quantity(itemReq.quantity())
                    .unitCost(unitCost)
                    .lineTotal(lineTotal)
                    .build();
            purchase.addItem(purchaseItem);
        }

        purchase.setTotalAmount(totalAmount.setScale(2, RoundingMode.HALF_UP));
        Purchase saved = purchaseRepository.save(purchase);

        if (confirm) {
            recordPurchaseStockMovements(saved, actor);
        }

        auditLogService.record(
                actorUserId,
                confirm ? "PURCHASE_CONFIRMED" : "PURCHASE_DRAFT_CREATED",
                "Purchase",
                saved.getId(),
                "Recorded purchase " + saved.getPurchaseNumber() + " total=" + saved.getTotalAmount()
                        + " status=" + saved.getStatus()
        );

        return purchaseMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PurchaseResponse> listPurchases(
            Long supplierId,
            PurchaseStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            String search,
            Pageable pageable
    ) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BusinessRuleException("INVALID_DATE_RANGE", "From date cannot be after to date.");
        }

        String trimmedSearch = StringUtils.hasText(search) ? search.trim() : null;
        Page<Purchase> page = purchaseRepository.searchPurchases(
                supplierId,
                status,
                fromDate,
                toDate,
                trimmedSearch,
                pageable
        );

        if (page.isEmpty()) {
            return page.map(purchaseMapper::toResponse);
        }

        List<Long> ids = page.getContent().stream().map(Purchase::getId).toList();
        Map<Long, Purchase> hydrated = purchaseRepository.findAllWithDetailsByIdIn(ids).stream()
                .collect(Collectors.toMap(Purchase::getId, Function.identity()));

        return page.map(p -> purchaseMapper.toResponse(hydrated.getOrDefault(p.getId(), p)));
    }

    @Override
    @Transactional(readOnly = true)
    public PurchaseResponse getPurchaseById(Long id) {
        Purchase purchase = purchaseRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResourceNotFoundException("Purchase not found with id: " + id));
        return purchaseMapper.toResponse(purchase);
    }

    @Override
    @Transactional
    public PurchaseResponse confirmPurchase(Long id, Long actorUserId) {
        Purchase purchase = purchaseRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResourceNotFoundException("Purchase not found with id: " + id));

        if (purchase.getStatus() != PurchaseStatus.DRAFT) {
            throw new BusinessRuleException(
                    "INVALID_PURCHASE_STATE",
                    "Only DRAFT purchases can be confirmed. Current status: " + purchase.getStatus()
            );
        }

        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + actorUserId));

        LocalDate today = LocalDate.now();
        for (PurchaseItem item : purchase.getItems()) {
            ProductBatch batch = item.getProductBatch();
            if (!batch.getExpiryDate().isAfter(today)) {
                throw new BusinessRuleException(
                        "EXPIRED_BATCH_NOT_ALLOWED",
                        "Cannot confirm purchase containing expired batch lot '" + batch.getLotNumber() + "'."
                );
            }

            boolean isFreshDraftBatch = !batch.isActive()
                    && stockMovementRepository.countByProductBatchId(batch.getId()) == 0;

            if (isFreshDraftBatch) {
                batch.setAvailableQuantity(item.getQuantity());
                batch.setActive(true);
            } else {
                batch.setReceivedQuantity(batch.getReceivedQuantity() + item.getQuantity());
                batch.setAvailableQuantity(batch.getAvailableQuantity() + item.getQuantity());
                batch.setPurchaseCost(item.getUnitCost());
                batch.setActive(true);
            }
            productBatchRepository.save(batch);
        }

        purchase.setStatus(PurchaseStatus.CONFIRMED);
        Purchase saved = purchaseRepository.save(purchase);

        recordPurchaseStockMovements(saved, actor);

        auditLogService.record(
                actorUserId,
                "PURCHASE_CONFIRMED",
                "Purchase",
                saved.getId(),
                "Confirmed draft purchase " + saved.getPurchaseNumber()
        );

        return purchaseMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public PurchaseResponse cancelPurchase(Long id, Long actorUserId) {
        Purchase purchase = purchaseRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResourceNotFoundException("Purchase not found with id: " + id));

        if (purchase.getStatus() == PurchaseStatus.CANCELLED) {
            throw new BusinessRuleException("ALREADY_CANCELLED", "Purchase is already cancelled.");
        }

        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + actorUserId));

        if (purchase.getStatus() == PurchaseStatus.CONFIRMED) {
            for (PurchaseItem item : purchase.getItems()) {
                ProductBatch batch = item.getProductBatch();
                if (batch.getAvailableQuantity() < item.getQuantity()) {
                    throw new BusinessRuleException(
                            "INSUFFICIENT_BATCH_STOCK_FOR_CANCEL",
                            "Cannot cancel purchase because batch lot '" + batch.getLotNumber()
                                    + "' only has " + batch.getAvailableQuantity()
                                    + " units available (requires " + item.getQuantity() + ")."
                    );
                }
            }

            for (PurchaseItem item : purchase.getItems()) {
                ProductBatch batch = item.getProductBatch();
                int newAvailable = batch.getAvailableQuantity() - item.getQuantity();
                batch.setAvailableQuantity(newAvailable);
                if (newAvailable == 0 && batch.getReceivedQuantity().equals(item.getQuantity())) {
                    batch.setActive(false);
                }
                ProductBatch savedBatch = productBatchRepository.save(batch);

                StockMovement reversal = StockMovement.builder()
                        .productBatch(savedBatch)
                        .movementType(StockMovementType.ADJUSTMENT)
                        .quantityDelta(-item.getQuantity())
                        .balanceAfter(savedBatch.getAvailableQuantity())
                        .referenceType("PURCHASE_CANCEL")
                        .referenceId(purchase.getId())
                        .remarks("Cancelled purchase " + purchase.getPurchaseNumber())
                        .performedBy(actor)
                        .build();
                stockMovementRepository.save(reversal);
            }
        }

        purchase.setStatus(PurchaseStatus.CANCELLED);
        Purchase saved = purchaseRepository.save(purchase);

        auditLogService.record(
                actorUserId,
                "PURCHASE_CANCELLED",
                "Purchase",
                saved.getId(),
                "Cancelled purchase " + saved.getPurchaseNumber()
        );

        return purchaseMapper.toResponse(saved);
    }

    private ProductBatch resolveOrCreateBatch(
            PurchaseItemRequest itemReq,
            BigDecimal unitCost,
            boolean confirm,
            LocalDate today,
            Set<Long> seenExistingBatchIds,
            Set<String> seenNewBatchKeys
    ) {
        if (itemReq.existingBatchId() != null) {
            if (!seenExistingBatchIds.add(itemReq.existingBatchId())) {
                throw new BusinessRuleException(
                        "DUPLICATE_PURCHASE_BATCH",
                        "Duplicate batch id " + itemReq.existingBatchId() + " in the same purchase request."
                );
            }

            ProductBatch existing = productBatchRepository.findByIdWithProduct(itemReq.existingBatchId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Product batch not found with id: " + itemReq.existingBatchId()));

            if (itemReq.productId() != null && !existing.getProduct().getId().equals(itemReq.productId())) {
                throw new BusinessRuleException(
                        "BATCH_PRODUCT_MISMATCH",
                        "Existing batch id " + itemReq.existingBatchId() + " does not belong to product id " + itemReq.productId()
                );
            }

            if (!existing.getProduct().isActive()) {
                throw new BusinessRuleException(
                        "INACTIVE_PRODUCT",
                        "Cannot purchase inactive product '" + existing.getProduct().getName() + "'."
                );
            }

            if (!existing.getExpiryDate().isAfter(today)) {
                throw new BusinessRuleException(
                        "EXPIRED_BATCH_NOT_ALLOWED",
                        "Cannot add purchase stock to an expired batch (lot '" + existing.getLotNumber() + "')."
                );
            }

            if (confirm) {
                existing.setReceivedQuantity(existing.getReceivedQuantity() + itemReq.quantity());
                existing.setAvailableQuantity(existing.getAvailableQuantity() + itemReq.quantity());
                existing.setPurchaseCost(unitCost);
                existing.setActive(true);
                return productBatchRepository.save(existing);
            }
            return existing;
        }

        if (itemReq.productId() == null || !StringUtils.hasText(itemReq.lotNumber())
                || itemReq.expiryDate() == null || itemReq.mrp() == null) {
            throw new BusinessRuleException(
                    "INVALID_PURCHASE_ITEM",
                    "New batch purchase items require productId, lotNumber, expiryDate, and mrp."
            );
        }

        Product product = productRepository.findByIdWithCategory(itemReq.productId())
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + itemReq.productId()));

        if (!product.isActive()) {
            throw new BusinessRuleException(
                    "INACTIVE_PRODUCT",
                    "Cannot create a batch for inactive product '" + product.getName() + "'."
            );
        }

        if (!itemReq.expiryDate().isAfter(today)) {
            throw new BusinessRuleException(
                    "EXPIRED_BATCH_NOT_ALLOWED",
                    "Expiry date must be in the future when recording purchased stock."
            );
        }

        if (itemReq.manufacturingDate() != null && !itemReq.manufacturingDate().isBefore(itemReq.expiryDate())) {
            throw new BusinessRuleException(
                    "INVALID_DATE_RANGE",
                    "Manufacturing date must be strictly before expiry date."
            );
        }

        BigDecimal mrp = itemReq.mrp().setScale(2, RoundingMode.HALF_UP);
        BigDecimal sellingPrice = itemReq.sellingPrice() != null
                ? itemReq.sellingPrice().setScale(2, RoundingMode.HALF_UP)
                : mrp;

        if (sellingPrice.compareTo(mrp) > 0) {
            throw new BusinessRuleException(
                    "SELLING_PRICE_EXCEEDS_MRP",
                    "Selling price (" + sellingPrice + ") cannot exceed MRP (" + mrp + ")."
            );
        }

        String lotNumber = itemReq.lotNumber().trim();
        String dedupKey = product.getId() + "::" + lotNumber.toLowerCase(Locale.ROOT) + "::" + itemReq.expiryDate();
        if (!seenNewBatchKeys.add(dedupKey)) {
            throw new BusinessRuleException(
                    "DUPLICATE_PURCHASE_BATCH",
                    "Duplicate product lot '" + lotNumber + "' and expiry '" + itemReq.expiryDate() + "' in purchase items."
            );
        }

        if (productBatchRepository.existsByProductIdAndLotNumberIgnoreCaseAndExpiryDate(
                product.getId(), lotNumber, itemReq.expiryDate())) {
            throw new DuplicateResourceException(
                    "Batch with lot '" + lotNumber + "' and expiry '" + itemReq.expiryDate() + "' already exists. Pass existingBatchId to replenish it."
            );
        }

        ProductBatch newBatch = ProductBatch.builder()
                .product(product)
                .lotNumber(lotNumber)
                .manufacturingDate(itemReq.manufacturingDate())
                .expiryDate(itemReq.expiryDate())
                .mrp(mrp)
                .sellingPrice(sellingPrice)
                .purchaseCost(unitCost)
                .receivedQuantity(itemReq.quantity())
                .availableQuantity(confirm ? itemReq.quantity() : 0)
                .qrToken(UUID.randomUUID().toString())
                .active(confirm)
                .build();

        return productBatchRepository.save(newBatch);
    }

    private void recordPurchaseStockMovements(Purchase purchase, User actor) {
        String supplierName = purchase.getSupplier().getName();
        for (PurchaseItem item : purchase.getItems()) {
            ProductBatch batch = item.getProductBatch();
            StockMovement movement = StockMovement.builder()
                    .productBatch(batch)
                    .movementType(StockMovementType.PURCHASE)
                    .quantityDelta(item.getQuantity())
                    .balanceAfter(batch.getAvailableQuantity())
                    .referenceType("PURCHASE")
                    .referenceId(purchase.getId())
                    .remarks("Purchase " + purchase.getPurchaseNumber() + " from " + supplierName)
                    .performedBy(actor)
                    .build();
            stockMovementRepository.save(movement);
        }
    }

    private String generatePurchaseNumber() {
        String datePart = DateTimeFormatter.BASIC_ISO_DATE.format(LocalDate.now());
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        return "PUR-" + datePart + "-" + suffix;
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
