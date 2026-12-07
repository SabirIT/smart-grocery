package com.smartgrocery.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackagingOcrParserTest {

    private final PackagingOcrParser parser = new PackagingOcrParser();

    @Test
    void parse_extractsIndianGroceryLabelFieldsCorrectly() {
        String sampleText = """
                Amul
                Amul Gold Full Cream Milk 1L
                MRP Rs. 68.00
                LOT: B204A
                MFG: 28/11/2026
                EXP: 15/01/2027
                8901262010016
                """;

        PackagingOcrParser.ParsedPackagingData data = parser.parse(sampleText);

        assertEquals("Amul", data.brand());
        assertEquals("Amul Gold Full Cream Milk 1L", data.productName());
        assertEquals(new BigDecimal("68.00"), data.mrp());
        assertEquals("B204A", data.lotNumber());
        assertEquals(LocalDate.of(2026, 11, 28), data.manufacturingDate());
        assertEquals(LocalDate.of(2027, 1, 15), data.expiryDate());
        assertEquals("8901262010016", data.barcode());
        assertTrue(data.confidenceScore().compareTo(new BigDecimal("80.00")) >= 0);
    }

    @Test
    void parse_handlesMonthYearExpiryAsEndOfMonth() {
        String sampleText = """
                Britannia
                Good Day Butter Cookies
                M.R.P. ₹40
                BATCH NO: GD991
                PKD: NOV 2026
                BEST BEFORE: DEC 2027
                """;

        PackagingOcrParser.ParsedPackagingData data = parser.parse(sampleText);

        assertEquals(new BigDecimal("40.00"), data.mrp());
        assertEquals("GD991", data.lotNumber());
        assertEquals(LocalDate.of(2026, 11, 1), data.manufacturingDate());
        assertEquals(LocalDate.of(2027, 12, 31), data.expiryDate());
    }

    @Test
    void parse_returnsZeroConfidenceForBlankText() {
        PackagingOcrParser.ParsedPackagingData data = parser.parse("   ");

        assertNull(data.productName());
        assertNull(data.mrp());
        assertEquals(new BigDecimal("0.00"), data.confidenceScore());
    }
}
