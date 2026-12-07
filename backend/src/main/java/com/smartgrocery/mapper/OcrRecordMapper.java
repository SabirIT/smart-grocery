package com.smartgrocery.mapper;

import com.smartgrocery.dto.response.OcrRecordResponse;
import com.smartgrocery.entity.OcrRecord;
import org.springframework.stereotype.Component;

@Component
public class OcrRecordMapper {

    public OcrRecordResponse toResponse(OcrRecord record) {
        return new OcrRecordResponse(
                record.getId(),
                record.getUploadedBy().getUsername(),
                record.getImagePath(),
                record.getOriginalFilename(),
                record.getContentType(),
                record.getFileSizeBytes(),
                record.getRawOcrText(),
                record.getExtractedProductName(),
                record.getExtractedBrand(),
                record.getExtractedMfgDate(),
                record.getExtractedExpiryDate(),
                record.getExtractedMrp(),
                record.getExtractedLotNumber(),
                record.getExtractedBarcode(),
                record.getConfidenceScore(),
                record.getStatus(),
                record.getErrorMessage(),
                record.getLinkedProduct() != null ? record.getLinkedProduct().getId() : null,
                record.getLinkedBatch() != null ? record.getLinkedBatch().getId() : null,
                record.getCreatedAt(),
                record.getVerifiedAt()
        );
    }
}
