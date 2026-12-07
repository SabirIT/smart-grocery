package com.smartgrocery.service;

import com.smartgrocery.dto.response.SaleItemResponse;
import com.smartgrocery.dto.response.SaleResponse;
import com.smartgrocery.dto.response.StoreSettingResponse;
import com.smartgrocery.enums.SaleStatus;
import com.smartgrocery.service.impl.OpenPdfSaleReceiptServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenPdfSaleReceiptServiceImplTest {

    @Mock
    private StoreSettingService storeSettingService;

    @Test
    void generateInvoicePdf_producesValidPdfBytes() {
        when(storeSettingService.getSettings()).thenReturn(
                new StoreSettingResponse(1L, "Smart Grocery Store", "Main Market", "9876543210", "29ABCDE1234F1Z5", 30, new BigDecimal("5.00"), Instant.now())
        );

        SaleResponse sale = new SaleResponse(
                10L,
                "INV-20261204-ABCD1234",
                "11111111-1111-1111-1111-111111111111",
                null,
                "Walk-in Customer",
                null,
                2L,
                "staff1",
                new BigDecimal("105.00"),
                new BigDecimal("0.00"),
                new BigDecimal("5.00"),
                new BigDecimal("105.00"),
                new BigDecimal("105.00"),
                new BigDecimal("0.00"),
                SaleStatus.COMPLETED,
                Instant.now(),
                List.of(new SaleItemResponse(
                        1L, 101L, 5L, "Ghee 500ml", "8901234567890", "LOT-1",
                        LocalDate.now().plusMonths(6), new BigDecimal("110.00"), new BigDecimal("105.00"),
                        1, new BigDecimal("5.00"), new BigDecimal("0.00"), new BigDecimal("5.00"),
                        new BigDecimal("105.00")
                ))
        );

        OpenPdfSaleReceiptServiceImpl pdfService = new OpenPdfSaleReceiptServiceImpl(storeSettingService);
        byte[] pdf = pdfService.generateInvoicePdf(sale);

        assertTrue(pdf.length > 200);
        String header = new String(pdf, 0, 5, StandardCharsets.US_ASCII);
        assertTrue(header.startsWith("%PDF-"));
    }
}
