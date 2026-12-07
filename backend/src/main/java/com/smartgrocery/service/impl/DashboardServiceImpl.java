package com.smartgrocery.service.impl;

import com.smartgrocery.dto.response.CustomerDueSummaryResponse;
import com.smartgrocery.dto.response.DailyProfitPointResponse;
import com.smartgrocery.dto.response.DashboardSummaryResponse;
import com.smartgrocery.dto.response.ProfitReportResponse;
import com.smartgrocery.dto.response.SupplierDueSummaryResponse;
import com.smartgrocery.dto.response.TopProductMetricResponse;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductReturn;
import com.smartgrocery.entity.ReturnItem;
import com.smartgrocery.entity.Sale;
import com.smartgrocery.entity.SaleItem;
import com.smartgrocery.enums.ReturnCondition;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.repository.ProductReturnRepository;
import com.smartgrocery.repository.SaleRepository;
import com.smartgrocery.service.DashboardService;
import com.smartgrocery.service.InventoryService;
import com.smartgrocery.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final SaleRepository saleRepository;
    private final ProductReturnRepository productReturnRepository;
    private final InventoryService inventoryService;
    private final PaymentService paymentService;

    @Override
    @Transactional
    public DashboardSummaryResponse getSummary(LocalDate fromDate, LocalDate toDate, boolean includeFinancials) {
        DateWindow window = resolveWindow(fromDate, toDate);
        List<Sale> sales = saleRepository.findSalesWithItemsBetween(window.fromInstant, window.toInstant);
        List<ProductReturn> returns = productReturnRepository.findCompletedReturnsBetween(window.fromInstant, window.toInstant);

        ProfitTotals totals = computeTotals(sales, returns);

        Map<Long, ProductMetricAcc> productStats = new HashMap<>();
        for (Sale sale : sales) {
            for (SaleItem item : sale.getItems()) {
                Product product = item.getProductBatch().getProduct();
                ProductMetricAcc acc = productStats.computeIfAbsent(
                        product.getId(),
                        id -> new ProductMetricAcc(id, product.getName(), product.getBarcode())
                );
                acc.quantitySold += item.getQuantity();
                acc.revenue = acc.revenue.add(item.getLineTotal());
            }
        }

        List<TopProductMetricResponse> topProducts = productStats.values().stream()
                .map(acc -> new TopProductMetricResponse(
                        acc.productId,
                        acc.productName,
                        acc.barcode,
                        acc.quantitySold,
                        acc.revenue.setScale(2, RoundingMode.HALF_UP)
                ))
                .sorted(Comparator.comparingLong(TopProductMetricResponse::quantitySold).reversed()
                        .thenComparing(TopProductMetricResponse::revenueGenerated, Comparator.reverseOrder()))
                .limit(10)
                .toList();

        long lowStockCount = inventoryService.getLowStockAlerts().size();
        long nearExpiryCount = inventoryService.getNearExpiryAlerts(null).size();
        long expiredCount = inventoryService.getExpiredStockAlerts().size();

        BigDecimal customerReceivables = paymentService.listCustomersWithDues().stream()
                .map(CustomerDueSummaryResponse::outstandingDue)
                .reduce(ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal supplierPayables = includeFinancials
                ? paymentService.listSuppliersWithDues().stream()
                .map(SupplierDueSummaryResponse::outstandingPayable)
                .reduce(ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP)
                : null;

        return new DashboardSummaryResponse(
                window.fromDate,
                window.toDate,
                sales.size(),
                totals.grossSales,
                totals.totalTax,
                totals.totalReturns,
                totals.netRevenue,
                includeFinancials ? totals.estimatedCogs : null,
                includeFinancials ? totals.grossProfit : null,
                lowStockCount,
                nearExpiryCount,
                expiredCount,
                customerReceivables,
                supplierPayables,
                topProducts
        );
    }

    @Override
    @Transactional(readOnly = true)
    public ProfitReportResponse getProfitReport(LocalDate fromDate, LocalDate toDate) {
        DateWindow window = resolveWindow(fromDate, toDate);
        ZoneId zone = ZoneId.systemDefault();

        List<Sale> sales = saleRepository.findSalesWithItemsBetween(window.fromInstant, window.toInstant);
        List<ProductReturn> returns = productReturnRepository.findCompletedReturnsBetween(window.fromInstant, window.toInstant);

        ProfitTotals totals = computeTotals(sales, returns);

        Map<LocalDate, DailyAcc> byDay = new TreeMap<>();
        for (Sale sale : sales) {
            LocalDate day = sale.getSaleDate().atZone(zone).toLocalDate();
            DailyAcc acc = byDay.computeIfAbsent(day, d -> new DailyAcc());
            acc.salesCount++;
            acc.grossSales = acc.grossSales.add(sale.getGrandTotal());
            for (SaleItem item : sale.getItems()) {
                BigDecimal cost = item.getUnitCostSnapshot()
                        .multiply(BigDecimal.valueOf(item.getQuantity()));
                acc.salesCogs = acc.salesCogs.add(cost);
            }
        }

        for (ProductReturn ret : returns) {
            LocalDate day = ret.getReturnDate().atZone(zone).toLocalDate();
            DailyAcc acc = byDay.computeIfAbsent(day, d -> new DailyAcc());
            acc.returnsAmount = acc.returnsAmount.add(ret.getTotalRefundAmount());
            for (ReturnItem ri : ret.getItems()) {
                if (ri.getItemCondition() == ReturnCondition.RESELLABLE) {
                    BigDecimal recoveredCost = ri.getSaleItem().getUnitCostSnapshot()
                            .multiply(BigDecimal.valueOf(ri.getQuantity()));
                    acc.recoveredCogs = acc.recoveredCogs.add(recoveredCost);
                }
            }
        }

        List<DailyProfitPointResponse> dailyPoints = byDay.entrySet().stream()
                .map(entry -> {
                    DailyAcc acc = entry.getValue();
                    BigDecimal netRev = acc.grossSales.subtract(acc.returnsAmount).setScale(2, RoundingMode.HALF_UP);
                    BigDecimal netCogs = acc.salesCogs.subtract(acc.recoveredCogs).max(ZERO).setScale(2, RoundingMode.HALF_UP);
                    BigDecimal profit = netRev.subtract(netCogs).setScale(2, RoundingMode.HALF_UP);
                    return new DailyProfitPointResponse(
                            entry.getKey(),
                            acc.salesCount,
                            acc.grossSales.setScale(2, RoundingMode.HALF_UP),
                            acc.returnsAmount.setScale(2, RoundingMode.HALF_UP),
                            netRev,
                            netCogs,
                            profit
                    );
                })
                .toList();

        return new ProfitReportResponse(
                window.fromDate,
                window.toDate,
                sales.size(),
                totals.grossSales,
                totals.totalDiscounts,
                totals.totalTax,
                totals.totalReturns,
                totals.netRevenue,
                totals.estimatedCogs,
                totals.grossProfit,
                dailyPoints
        );
    }

    private ProfitTotals computeTotals(List<Sale> sales, List<ProductReturn> returns) {
        BigDecimal grossSales = ZERO;
        BigDecimal totalDiscounts = ZERO;
        BigDecimal totalTax = ZERO;
        BigDecimal salesCogs = ZERO;

        for (Sale sale : sales) {
            grossSales = grossSales.add(sale.getGrandTotal());
            totalDiscounts = totalDiscounts.add(sale.getDiscountAmount());
            totalTax = totalTax.add(sale.getTaxAmount());
            for (SaleItem item : sale.getItems()) {
                BigDecimal cost = item.getUnitCostSnapshot()
                        .multiply(BigDecimal.valueOf(item.getQuantity()));
                salesCogs = salesCogs.add(cost);
            }
        }

        BigDecimal totalReturns = ZERO;
        BigDecimal recoveredCogs = ZERO;
        for (ProductReturn ret : returns) {
            totalReturns = totalReturns.add(ret.getTotalRefundAmount());
            for (ReturnItem ri : ret.getItems()) {
                if (ri.getItemCondition() == ReturnCondition.RESELLABLE) {
                    BigDecimal recovered = ri.getSaleItem().getUnitCostSnapshot()
                            .multiply(BigDecimal.valueOf(ri.getQuantity()));
                    recoveredCogs = recoveredCogs.add(recovered);
                }
            }
        }

        BigDecimal netRevenue = grossSales.subtract(totalReturns).setScale(2, RoundingMode.HALF_UP);
        BigDecimal netCogs = salesCogs.subtract(recoveredCogs).max(ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal grossProfit = netRevenue.subtract(netCogs).setScale(2, RoundingMode.HALF_UP);

        return new ProfitTotals(
                grossSales.setScale(2, RoundingMode.HALF_UP),
                totalDiscounts.setScale(2, RoundingMode.HALF_UP),
                totalTax.setScale(2, RoundingMode.HALF_UP),
                totalReturns.setScale(2, RoundingMode.HALF_UP),
                netRevenue,
                netCogs,
                grossProfit
        );
    }

    private DateWindow resolveWindow(LocalDate fromDate, LocalDate toDate) {
        LocalDate end = toDate != null ? toDate : LocalDate.now();
        LocalDate start = fromDate != null ? fromDate : end.minusDays(29);
        if (start.isAfter(end)) {
            throw new BusinessRuleException("INVALID_DATE_RANGE", "From date cannot be after to date.");
        }
        ZoneId zone = ZoneId.systemDefault();
        Instant fromInstant = start.atStartOfDay(zone).toInstant();
        Instant toInstant = end.plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1);
        return new DateWindow(start, end, fromInstant, toInstant);
    }

    private record DateWindow(LocalDate fromDate, LocalDate toDate, Instant fromInstant, Instant toInstant) {
    }

    private record ProfitTotals(
            BigDecimal grossSales,
            BigDecimal totalDiscounts,
            BigDecimal totalTax,
            BigDecimal totalReturns,
            BigDecimal netRevenue,
            BigDecimal estimatedCogs,
            BigDecimal grossProfit
    ) {
    }

    private static final class ProductMetricAcc {
        private final Long productId;
        private final String productName;
        private final String barcode;
        private long quantitySold = 0;
        private BigDecimal revenue = ZERO;

        private ProductMetricAcc(Long productId, String productName, String barcode) {
            this.productId = productId;
            this.productName = productName;
            this.barcode = barcode;
        }
    }

    private static final class DailyAcc {
        private long salesCount = 0;
        private BigDecimal grossSales = ZERO;
        private BigDecimal returnsAmount = ZERO;
        private BigDecimal salesCogs = ZERO;
        private BigDecimal recoveredCogs = ZERO;
    }
}
