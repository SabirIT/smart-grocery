package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.OcrVerifyRequest;
import com.smartgrocery.dto.request.ProductBatchRequest;
import com.smartgrocery.dto.request.ProductRequest;
import com.smartgrocery.dto.response.OcrRecordResponse;
import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.dto.response.ProductResponse;
import com.smartgrocery.entity.OcrRecord;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.OcrStatus;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.OcrRecordMapper;
import com.smartgrocery.repository.OcrRecordRepository;
import com.smartgrocery.repository.ProductBatchRepository;
import com.smartgrocery.repository.ProductRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.ImageStorageService;
import com.smartgrocery.service.OcrService;
import com.smartgrocery.service.OcrTextExtractor;
import com.smartgrocery.service.ProductBatchService;
import com.smartgrocery.service.ProductService;
import com.smartgrocery.util.PackagingOcrParser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class OcrServiceImpl implements OcrService {

    private final OcrRecordRepository ocrRecordRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductBatchRepository productBatchRepository;
    private final ImageStorageService imageStorageService;
    private final OcrTextExtractor ocrTextExtractor;
    private final PackagingOcrParser packagingOcrParser;
    private final ProductService productService;
    private final ProductBatchService productBatchService;
    private final OcrRecordMapper ocrRecordMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public OcrRecordResponse extractFromImage(MultipartFile file, Long actorUserId) {
        User uploader = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + actorUserId));

        ImageStorageService.StoredImage stored = imageStorageService.storeOcrImage(file);
        Path storedPath = imageStorageService.resolveSafePath(stored.relativePath());

        OcrRecord.OcrRecordBuilder builder = OcrRecord.builder()
                .uploadedBy(uploader)
                .imagePath(stored.relativePath())
                .originalFilename(stored.originalFilename())
                .contentType(stored.contentType())
                .fileSizeBytes(stored.fileSizeBytes());

        try {
            String rawText = ocrTextExtractor.extractText(storedPath);
            if (!StringUtils.hasText(rawText)) {
                builder.status(OcrStatus.FAILED)
                        .errorMessage("No readable text detected in packaging image. Please enter details manually.");
            } else {
                PackagingOcrParser.ParsedPackagingData parsed = packagingOcrParser.parse(rawText);
                builder.rawOcrText(rawText)
                        .extractedProductName(parsed.productName())
                        .extractedBrand(parsed.brand())
                        .extractedMfgDate(parsed.manufacturingDate())
                        .extractedExpiryDate(parsed.expiryDate())
                        .extractedMrp(parsed.mrp())
                        .extractedLotNumber(parsed.lotNumber())
                        .extractedBarcode(parsed.barcode())
                        .confidenceScore(parsed.confidenceScore())
                        .status(OcrStatus.PENDING);
            }
        } catch (BusinessRuleException ex) {
            builder.status(OcrStatus.FAILED)
                    .errorMessage(ex.getMessage());
        }

        OcrRecord saved = ocrRecordRepository.save(builder.build());
        return ocrRecordMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public OcrRecordResponse verifyAndSave(Long ocrId, OcrVerifyRequest request, Long actorUserId) {
        OcrRecord record = ocrRecordRepository.findByIdWithAssociations(ocrId)
                .orElseThrow(() -> new ResourceNotFoundException("OCR record not found with id: " + ocrId));

        if (record.getStatus() == OcrStatus.VERIFIED) {
            throw new BusinessRuleException("OCR_ALREADY_VERIFIED", "This OCR scan has already been verified and saved.");
        }
        if (record.getStatus() == OcrStatus.REJECTED) {
            throw new BusinessRuleException("OCR_ALREADY_REJECTED", "Rejected OCR scans cannot be verified.");
        }

        Long targetProductId = resolveOrCreateProductId(request, record.getImagePath(), actorUserId);

        ProductBatchRequest batchRequest = new ProductBatchRequest(
                targetProductId,
                request.lotNumber(),
                request.manufacturingDate(),
                request.expiryDate(),
                request.mrp(),
                request.sellingPrice(),
                request.purchaseCost(),
                request.receivedQuantity(),
                StringUtils.hasText(request.remarks()) ? request.remarks() : "Verified from OCR scan #" + ocrId
        );
        ProductBatchResponse createdBatch = productBatchService.createBatch(batchRequest, actorUserId);

        Product linkedProduct = productRepository.getReferenceById(targetProductId);
        ProductBatch linkedBatch = productBatchRepository.getReferenceById(createdBatch.id());

        record.setLinkedProduct(linkedProduct);
        record.setLinkedBatch(linkedBatch);
        record.setStatus(OcrStatus.VERIFIED);
        record.setErrorMessage(null);
        record.setVerifiedAt(Instant.now());

        OcrRecord saved = ocrRecordRepository.save(record);
        auditLogService.record(
                actorUserId,
                "OCR_VERIFIED",
                "OcrRecord",
                saved.getId(),
                "Verified OCR #" + saved.getId() + " into productId=" + targetProductId + ", batchId=" + createdBatch.id()
        );
        return ocrRecordMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public OcrRecordResponse rejectRecord(Long ocrId, String reason, Long actorUserId) {
        OcrRecord record = ocrRecordRepository.findByIdWithAssociations(ocrId)
                .orElseThrow(() -> new ResourceNotFoundException("OCR record not found with id: " + ocrId));

        if (record.getStatus() == OcrStatus.VERIFIED) {
            throw new BusinessRuleException("OCR_ALREADY_VERIFIED", "Verified OCR scans cannot be rejected.");
        }

        record.setStatus(OcrStatus.REJECTED);
        record.setErrorMessage(StringUtils.hasText(reason) ? reason.trim() : "Rejected by user");
        OcrRecord saved = ocrRecordRepository.save(record);

        auditLogService.record(
                actorUserId,
                "OCR_REJECTED",
                "OcrRecord",
                saved.getId(),
                "Rejected OCR #" + saved.getId()
        );
        return ocrRecordMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public OcrRecordResponse getById(Long id) {
        OcrRecord record = ocrRecordRepository.findByIdWithAssociations(id)
                .orElseThrow(() -> new ResourceNotFoundException("OCR record not found with id: " + id));
        return ocrRecordMapper.toResponse(record);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OcrRecordResponse> listRecords(OcrStatus status, Pageable pageable) {
        return ocrRecordRepository.findByStatusFiltered(status, pageable)
                .map(ocrRecordMapper::toResponse);
    }

    private Long resolveOrCreateProductId(OcrVerifyRequest request, String storedImagePath, Long actorUserId) {
        if (request.existingProductId() != null) {
            Product existing = productRepository.findByIdWithCategory(request.existingProductId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + request.existingProductId()));
            if (!existing.isActive()) {
                throw new BusinessRuleException("INACTIVE_PRODUCT", "Cannot register a batch for an inactive product.");
            }
            return existing.getId();
        }

        if (request.categoryId() == null
                || !StringUtils.hasText(request.productName())
                || !StringUtils.hasText(request.brand())
                || !StringUtils.hasText(request.barcode())
                || request.unit() == null) {
            throw new BusinessRuleException(
                    "PRODUCT_FIELDS_REQUIRED",
                    "Provide existingProductId or complete new product fields (categoryId, productName, brand, barcode, unit)."
            );
        }

        ProductRequest productRequest = new ProductRequest(
                request.categoryId(),
                request.productName(),
                request.brand(),
                request.barcode(),
                request.description(),
                request.unit(),
                request.taxRate(),
                request.minStockThreshold(),
                storedImagePath
        );
        ProductResponse created = productService.createProduct(productRequest, actorUserId);
        return created.id();
    }
}
