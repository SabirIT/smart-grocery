package com.smartgrocery.dto.response;

import com.smartgrocery.enums.OcrStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record OcrRecordResponse(
        Long id,
        String uploadedByUsername,
        String imagePath,
        String originalFilename,
        String contentType,
        Long fileSizeBytes,
        String rawOcrText,
        String extractedProductName,
        String extractedBrand,
        LocalDate extractedMfgDate,
        LocalDate extractedExpiryDate,
        BigDecimal extractedMrp,
        String extractedLotNumber,
        String extractedBarcode,
        BigDecimal confidenceScore,
        OcrStatus status,
        String errorMessage,
        Long linkedProductId,
        Long linkedBatchId,
        Instant createdAt,
        Instant verifiedAt
) {
}
