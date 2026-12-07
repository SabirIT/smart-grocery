package com.smartgrocery.service;

import com.smartgrocery.dto.response.CustomerDueSummaryResponse;
import com.smartgrocery.dto.response.DashboardSummaryResponse;
import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.dto.response.ProductStockSummaryResponse;
import com.smartgrocery.dto.response.ProfitReportResponse;
import com.smartgrocery.dto.response.SupplierDueSummaryResponse;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.ProductReturn;
import com.smartgrocery.entity.ReturnItem;
import com.smartgrocery.entity.Sale;
import com.smartgrocery.entity.SaleItem;
import com.smartgrocery.enums.ReturnCondition;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.repository.ProductReturnRepository;
import com.smartgrocery.repository.SaleRepository;
import com.smartgrocery.service.impl.DashboardServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceImplTest {

    @Mock
    private SaleRepository saleRepository;
    @Mock
    private ProductReturnRepository productReturnRepository;
    @Mock
    private InventoryService inventoryService;
    @Mock
    private PaymentService paymentService;

    private DashboardServiceImpl dashboardService;

    @BeforeEach
    void setUp() {
        dashboardService = new DashboardServiceImpl(
                saleRepository,
                productReturnRepository,
                inventoryService,
                paymentService
        );
    }

    @Test
    void getSummary_masksAdminFinancialsForStaffAndComputesAlertsAndReceivables() {
        Sale sale = sampleSale(new BigDecimal("200.00"), new BigDecimal("10.00"), new BigDecimal("80.00"), 2);
        when(saleRepository.findSalesWithItemsBetween(any(), any())).thenReturn(List.of(sale));
        when(productReturnRepository.findCompletedReturnsBetween(any(), any())).thenReturn(List.of());
        when(inventoryService.getLowStockAlerts()).thenReturn(List.of(mock(ProductStockSummaryResponse.class)));
        when(inventoryService.getNearExpiryAlerts(null)).thenReturn(List.of(mock(ProductBatchResponse.class), mock(ProductBatchResponse.class)));
        when(inventoryService.getExpiredStockAlerts()).thenReturn(List.of());
        when(paymentService.listCustomersWithDues()).thenReturn(List.of(
                new CustomerDueSummaryResponse(1L, "Aarav", "9876543210", new BigDecimal("500.00"), BigDecimal.ZERO, new BigDecimal("500.00"), new BigDecimal("350.00"), new BigDecimal("150.00"), List.of())
        ));

        DashboardSummaryResponse staffSummary = dashboardService.getSummary(
                LocalDate.now().minusDays(7),
                LocalDate.now(),
                false
        );

        assertEquals(1L, staffSummary.totalSalesCount());
        assertEquals(new BigDecimal("200.00"), staffSummary.totalSalesRevenue());
        assertEquals(new BigDecimal("10.00"), staffSummary.totalTaxCollected());
        assertEquals(new BigDecimal("200.00"), staffSummary.netRevenue());
        assertNull(staffSummary.estimatedCogs());
        assertNull(staffSummary.grossProfit());
        assertNull(staffSummary.totalSupplierPayables());
        assertEquals(1L, staffSummary.lowStockProductCount());
        assertEquals(2L, staffSummary.nearExpiryBatchCount());
        assertEquals(new BigDecimal("150.00"), staffSummary.totalCustomerReceivables());
        assertEquals(1, staffSummary.topSellingProducts().size());
        verify(paymentService, never()).listSuppliersWithDues();
    }

    @Test
    void getSummary_includesCogsProfitAndPayablesForAdmin() {
        Sale sale = sampleSale(new BigDecimal("200.00"), new BigDecimal("10.00"), new BigDecimal("70.00"), 2);
        when(saleRepository.findSalesWithItemsBetween(any(), any())).thenReturn(List.of(sale));
        when(productReturnRepository.findCompletedReturnsBetween(any(), any())).thenReturn(List.of());
        when(inventoryService.getLowStockAlerts()).thenReturn(List.of());
        when(inventoryService.getNearExpiryAlerts(null)).thenReturn(List.of());
        when(inventoryService.getExpiredStockAlerts()).thenReturn(List.of());
        when(paymentService.listCustomersWithDues()).thenReturn(List.of());
        when(paymentService.listSuppliersWithDues()).thenReturn(List.of(
                new SupplierDueSummaryResponse(2L, "Metro", "9988776655", new BigDecimal("1200.00"), new BigDecimal("400.00"), new BigDecimal("800.00"), List.of())
        ));

        DashboardSummaryResponse adminSummary = dashboardService.getSummary(null, null, true);

        assertEquals(new BigDecimal("140.00"), adminSummary.estimatedCogs());
        assertEquals(new BigDecimal("60.00"), adminSummary.grossProfit());
        assertEquals(new BigDecimal("800.00"), adminSummary.totalSupplierPayables());
        assertNotNull(adminSummary.fromDate());
        assertNotNull(adminSummary.toDate());
    }

    @Test
    void getProfitReport_subtractsReturnsAndRecoversCogsOnlyForResellableItems() {
        Sale sale = sampleSale(new BigDecimal("300.00"), new BigDecimal("15.00"), new BigDecimal("60.00"), 3);
        SaleItem saleItem = sale.getItems().get(0);

        ProductReturn ret = ProductReturn.builder()
                .id(50L)
                .returnDate(sale.getSaleDate())
                .totalRefundAmount(new BigDecimal("100.00"))
                .build();
        ReturnItem resellable = ReturnItem.builder()
                .saleItem(saleItem)
                .quantity(1)
                .itemCondition(ReturnCondition.RESELLABLE)
                .build();
        ret.setItems(List.of(resellable));

        when(saleRepository.findSalesWithItemsBetween(any(), any())).thenReturn(List.of(sale));
        when(productReturnRepository.findCompletedReturnsBetween(any(), any())).thenReturn(List.of(ret));

        ProfitReportResponse report = dashboardService.getProfitReport(
                LocalDate.now().minusDays(2),
                LocalDate.now()
        );

        assertEquals(new BigDecimal("300.00"), report.grossSales());
        assertEquals(new BigDecimal("100.00"), report.totalReturnsAmount());
        assertEquals(new BigDecimal("200.00"), report.netRevenue());
        assertEquals(new BigDecimal("120.00"), report.estimatedCogs());
        assertEquals(new BigDecimal("80.00"), report.grossProfit());
        assertEquals(1, report.dailyBreakdown().size());
    }

    @Test
    void getSummary_rejectsInvertedDateRange() {
        LocalDate today = LocalDate.now();
        assertThrows(BusinessRuleException.class, () ->
                dashboardService.getSummary(today, today.minusDays(5), true));
    }

    private Sale sampleSale(BigDecimal grandTotal, BigDecimal taxAmount, BigDecimal unitCost, int qty) {
        Product product = Product.builder().id(10L).name("Organic Ghee").barcode("8901111111111").build();
        ProductBatch batch = ProductBatch.builder().id(100L).product(product).lotNumber("LOT-1").build();
        SaleItem item = SaleItem.builder()
                .id(200L)
                .productBatch(batch)
                .quantity(qty)
                .unitCostSnapshot(unitCost)
                .lineTotal(grandTotal)
                .build();
        return Sale.builder()
                .id(1L)
                .invoiceNumber("INV-20261204-0001")
                .saleDate(Instant.now())
                .grandTotal(grandTotal)
                .discountAmount(BigDecimal.ZERO)
                .taxAmount(taxAmount)
                .items(List.of(item))
                .build();
    }
}
