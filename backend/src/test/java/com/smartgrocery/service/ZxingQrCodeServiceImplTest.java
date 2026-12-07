package com.smartgrocery.service;

import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.service.impl.ZxingQrCodeServiceImpl;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZxingQrCodeServiceImplTest {

    private final ZxingQrCodeServiceImpl qrCodeService = new ZxingQrCodeServiceImpl();

    @Test
    void generateQrPng_returnsValidPngSignatureBytes() {
        byte[] png = qrCodeService.generateQrPng("7c9e6679-7425-40de-944b-e07fc1f90ae7", 250);

        assertTrue(png.length > 100);
        // PNG magic header: 0x89 P N G
        assertEquals((byte) 0x89, png[0]);
        assertEquals((byte) 'P', png[1]);
        assertEquals((byte) 'N', png[2]);
        assertEquals((byte) 'G', png[3]);
    }

    @Test
    void generateQrPng_rejectsOutOfBoundsSizeAndBlankContent() {
        assertThrows(BusinessRuleException.class, () -> qrCodeService.generateQrPng("", 250));
        assertThrows(BusinessRuleException.class, () -> qrCodeService.generateQrPng("abc-123", 50));
        assertThrows(BusinessRuleException.class, () -> qrCodeService.generateQrPng("abc-123", 1500));
    }

    @Test
    void generateBatchLabelPdf_returnsValidPdfDocument() {
        ProductBatchResponse batch = new ProductBatchResponse(
                1L,
                10L,
                "Amul Gold Milk 1L",
                "Amul",
                "8901262010016",
                "LOT-2026-A1",
                LocalDate.of(2026, 11, 28),
                LocalDate.of(2027, 1, 15),
                new BigDecimal("68.00"),
                new BigDecimal("66.00"),
                new BigDecimal("54.00"),
                40,
                40,
                0,
                0,
                0,
                "7c9e6679-7425-40de-944b-e07fc1f90ae7",
                true,
                false,
                false,
                Instant.now()
        );

        byte[] pdf = qrCodeService.generateBatchLabelPdf(batch);
        String header = new String(pdf, 0, Math.min(5, pdf.length), StandardCharsets.US_ASCII);

        assertTrue(pdf.length > 500);
        assertEquals("%PDF-", header);
    }
}
