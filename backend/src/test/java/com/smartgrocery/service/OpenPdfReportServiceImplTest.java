package com.smartgrocery.service;

import com.smartgrocery.dto.response.DailyProfitPointResponse;
import com.smartgrocery.dto.response.ProductStockSummaryResponse;
import com.smartgrocery.dto.response.ProfitReportResponse;
import com.smartgrocery.dto.response.ReportTypeInfoResponse;
import com.smartgrocery.dto.response.StoreSettingResponse;
import com.smartgrocery.entity.Sale;
import com.smartgrocery.enums.ReportType;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.repository.PurchaseRepository;
import com.smartgrocery.repository.SaleRepository;
import com.smartgrocery.service.impl.OpenPdfReportServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenPdfReportServiceImplTest {

    @Mock
    private StoreSettingService storeSettingService;
    @Mock
    private SaleRepository saleRepository;
    @Mock
    private PurchaseRepository purchaseRepository;
    @Mock
    private InventoryService inventoryService;
    @Mock
    private PaymentService paymentService;
    @Mock
    private DashboardService dashboardService;

    private OpenPdfReportServiceImpl reportService;

    @BeforeEach
    void setUp() {
        reportService = new OpenPdfReportServiceImpl(
                storeSettingService,
                saleRepository,
                purchaseRepository,
                inventoryService,
                paymentService,
                dashboardService
        );
    }

    @Test
    void listAvailableReportTypes_returnsAllNineSupportedTypes() {
        List<ReportTypeInfoResponse> types = reportService.listAvailableReportTypes();
        assertEquals(9, types.size());
    }

    @Test
    void generatePdfReport_salesAndProfitAndValuationProduceValidPdfBytes() {
        when(storeSettingService.getSettings()).thenReturn(
                new StoreSettingResponse(1L, "Smart Grocery Store", "Main Market", "9876543210", "29ABCDE1234F1Z5", 30, new BigDecimal("5.00"), Instant.now())
        );

        Sale sale = Sale.builder()
                .id(1L)
                .invoiceNumber("INV-20261204-0001")
                .saleDate(Instant.now())
                .subtotal(new BigDecimal("100.00"))
                .discountAmount(BigDecimal.ZERO)
                .taxAmount(new BigDecimal("5.00"))
                .grandTotal(new BigDecimal("100.00"))
                .build();
        when(saleRepository.findSalesWithItemsBetween(any(), any())).thenReturn(List.of(sale));

        byte[] salesPdf = reportService.generatePdfReport(ReportType.SALES_SUMMARY, LocalDate.now().minusDays(7), LocalDate.now(), null);
        assertTrue(new String(salesPdf, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"));

        when(inventoryService.getStockSummary(eq(null), eq(null), eq(true), any()))
                .thenReturn(new PageImpl<>(List.of(
                        new ProductStockSummaryResponse(1L, "890123", "Basmati Rice", "India Gate", "Grains", 50, 10, false, false, 0, new BigDecimal("4500.00"))
                )));
        byte[] valuationPdf = reportService.generatePdfReport(ReportType.INVENTORY_VALUATION, null, null, null);
        assertTrue(new String(valuationPdf, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"));

        when(dashboardService.getProfitReport(any(), any())).thenReturn(
                new ProfitReportResponse(
                        LocalDate.now().minusDays(7), LocalDate.now(), 1L,
                        new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("5.00"), BigDecimal.ZERO,
                        new BigDecimal("100.00"), new BigDecimal("60.00"), new BigDecimal("40.00"),
                        List.of(new DailyProfitPointResponse(LocalDate.now(), 1L, new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"), new BigDecimal("60.00"), new BigDecimal("40.00")))
                )
        );
        byte[] profitPdf = reportService.generatePdfReport(ReportType.PROFIT_LOSS, LocalDate.now().minusDays(7), LocalDate.now(), null);
        assertTrue(new String(profitPdf, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"));
    }

    @Test
    void generatePdfReport_rejectsInvalidDateRange() {
        LocalDate today = LocalDate.now();
        assertThrows(BusinessRuleException.class, () ->
                reportService.generatePdfReport(ReportType.SALES_SUMMARY, today, today.minusDays(1), null));
    }
}
