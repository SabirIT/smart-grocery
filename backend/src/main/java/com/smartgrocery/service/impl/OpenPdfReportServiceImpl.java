package com.smartgrocery.service.impl;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.smartgrocery.dto.response.CustomerDueSummaryResponse;
import com.smartgrocery.dto.response.DailyProfitPointResponse;
import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.dto.response.ProductStockSummaryResponse;
import com.smartgrocery.dto.response.ProfitReportResponse;
import com.smartgrocery.dto.response.ReportTypeInfoResponse;
import com.smartgrocery.dto.response.StoreSettingResponse;
import com.smartgrocery.dto.response.SupplierDueSummaryResponse;
import com.smartgrocery.entity.Purchase;
import com.smartgrocery.entity.Sale;
import com.smartgrocery.enums.ReportType;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.repository.PurchaseRepository;
import com.smartgrocery.repository.SaleRepository;
import com.smartgrocery.service.DashboardService;
import com.smartgrocery.service.InventoryService;
import com.smartgrocery.service.PaymentService;
import com.smartgrocery.service.ReportService;
import com.smartgrocery.service.StoreSettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OpenPdfReportServiceImpl implements ReportService {

    private static final DateTimeFormatter TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final StoreSettingService storeSettingService;
    private final SaleRepository saleRepository;
    private final PurchaseRepository purchaseRepository;
    private final InventoryService inventoryService;
    private final PaymentService paymentService;
    private final DashboardService dashboardService;

    @Override
    public List<ReportTypeInfoResponse> listAvailableReportTypes() {
        return List.of(
                new ReportTypeInfoResponse(ReportType.SALES_SUMMARY, "Sales Summary", "Date-filtered invoices, GST, discounts, and sales totals.", true, false),
                new ReportTypeInfoResponse(ReportType.PURCHASE_SUMMARY, "Purchase Summary", "Date-filtered supplier invoices, status, and procurement spend.", true, false),
                new ReportTypeInfoResponse(ReportType.INVENTORY_VALUATION, "Inventory Valuation", "Product-wise sellable stock counts and cost valuation.", false, false),
                new ReportTypeInfoResponse(ReportType.LOW_STOCK_ALERTS, "Low Stock Alerts", "Active products at or below configured minimum stock thresholds.", false, false),
                new ReportTypeInfoResponse(ReportType.NEAR_EXPIRY_ALERTS, "Near-Expiry Alerts", "Sellable batches approaching expiry within alert window.", false, true),
                new ReportTypeInfoResponse(ReportType.EXPIRED_STOCK, "Expired Stock Report", "Expired batches with remaining units awaiting write-off.", false, false),
                new ReportTypeInfoResponse(ReportType.PROFIT_LOSS, "Profit & Loss Summary", "Net revenue, returns, COGS snapshot, and daily gross profit.", true, false),
                new ReportTypeInfoResponse(ReportType.CUSTOMER_DUES, "Customer Receivables", "Customers with outstanding credit balances.", false, false),
                new ReportTypeInfoResponse(ReportType.SUPPLIER_PAYABLES, "Supplier Payables", "Suppliers with open payable invoice balances.", false, false)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] generatePdfReport(ReportType reportType, LocalDate fromDate, LocalDate toDate, Integer days) {
        LocalDate end = toDate != null ? toDate : LocalDate.now();
        LocalDate start = fromDate != null ? fromDate : end.minusDays(29);
        if (start.isAfter(end)) {
            throw new BusinessRuleException("INVALID_DATE_RANGE", "From date cannot be after to date.");
        }

        StoreSettingResponse store = storeSettingService.getSettings();

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4.rotate(), 28, 28, 28, 28);
            PdfWriter.getInstance(document, out);
            document.open();

            Font storeFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, Color.BLACK);
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, new Color(21, 94, 66));
            Font metaFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.DARK_GRAY);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.BLACK);
            Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);

            Paragraph storeHeader = new Paragraph(store.storeName(), storeFont);
            document.add(storeHeader);

            Paragraph reportTitle = new Paragraph(formatTitle(reportType), titleFont);
            reportTitle.setSpacingAfter(2f);
            document.add(reportTitle);

            Paragraph generatedMeta = new Paragraph(
                    "Generated: " + TS_FMT.format(Instant.now())
                            + (usesDateWindow(reportType) ? "   |   Period: " + start + " to " + end : ""),
                    metaFont
            );
            generatedMeta.setSpacingAfter(12f);
            document.add(generatedMeta);

            switch (reportType) {
                case SALES_SUMMARY -> buildSalesTable(document, start, end, headerFont, cellFont);
                case PURCHASE_SUMMARY -> buildPurchasesTable(document, start, end, headerFont, cellFont);
                case INVENTORY_VALUATION -> buildInventoryValuationTable(document, headerFont, cellFont);
                case LOW_STOCK_ALERTS -> buildLowStockTable(document, headerFont, cellFont);
                case NEAR_EXPIRY_ALERTS -> buildNearExpiryTable(document, days, headerFont, cellFont);
                case EXPIRED_STOCK -> buildExpiredTable(document, headerFont, cellFont);
                case PROFIT_LOSS -> buildProfitTable(document, start, end, headerFont, cellFont);
                case CUSTOMER_DUES -> buildCustomerDuesTable(document, headerFont, cellFont);
                case SUPPLIER_PAYABLES -> buildSupplierPayablesTable(document, headerFont, cellFont);
            }

            document.close();
            return out.toByteArray();
        } catch (DocumentException | IOException ex) {
            throw new BusinessRuleException("REPORT_PDF_FAILED", "Failed to generate PDF report for " + reportType);
        }
    }

    private void buildSalesTable(Document doc, LocalDate start, LocalDate end, Font hf, Font cf) throws DocumentException {
        ZoneId zone = ZoneId.systemDefault();
        List<Sale> sales = saleRepository.findSalesWithItemsBetween(
                start.atStartOfDay(zone).toInstant(),
                end.plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1)
        );
        PdfPTable table = createTable(new float[]{18f, 16f, 20f, 12f, 10f, 10f, 14f},
                List.of("Invoice No", "Date", "Customer", "Subtotal", "Discount", "GST", "Grand Total"), hf);
        BigDecimal total = BigDecimal.ZERO;
        for (Sale s : sales) {
            addCell(table, s.getInvoiceNumber(), cf, Element.ALIGN_LEFT);
            addCell(table, TS_FMT.format(s.getSaleDate()), cf, Element.ALIGN_LEFT);
            addCell(table, s.getCustomer() != null ? s.getCustomer().getName() : "Walk-in", cf, Element.ALIGN_LEFT);
            addCell(table, s.getSubtotal().toString(), cf, Element.ALIGN_RIGHT);
            addCell(table, s.getDiscountAmount().toString(), cf, Element.ALIGN_RIGHT);
            addCell(table, s.getTaxAmount().toString(), cf, Element.ALIGN_RIGHT);
            addCell(table, s.getGrandTotal().toString(), cf, Element.ALIGN_RIGHT);
            total = total.add(s.getGrandTotal());
        }
        doc.add(table);
        doc.add(summaryParagraph("Invoices: " + sales.size() + "   |   Total Sales: INR " + total, hf));
    }

    private void buildPurchasesTable(Document doc, LocalDate start, LocalDate end, Font hf, Font cf) throws DocumentException {
        List<Purchase> purchases = purchaseRepository.findPurchasesBetween(start, end);
        PdfPTable table = createTable(new float[]{20f, 14f, 24f, 16f, 12f, 14f},
                List.of("Purchase No", "Date", "Supplier", "Supplier Inv", "Status", "Total Amount"), hf);
        BigDecimal total = BigDecimal.ZERO;
        for (Purchase p : purchases) {
            addCell(table, p.getPurchaseNumber(), cf, Element.ALIGN_LEFT);
            addCell(table, p.getPurchaseDate().toString(), cf, Element.ALIGN_LEFT);
            addCell(table, p.getSupplier().getName(), cf, Element.ALIGN_LEFT);
            addCell(table, p.getSupplierInvoiceNo(), cf, Element.ALIGN_LEFT);
            addCell(table, p.getStatus().name(), cf, Element.ALIGN_LEFT);
            addCell(table, p.getTotalAmount().toString(), cf, Element.ALIGN_RIGHT);
            total = total.add(p.getTotalAmount());
        }
        doc.add(table);
        doc.add(summaryParagraph("Purchase Records: " + purchases.size() + "   |   Total Amount: INR " + total, hf));
    }

    private void buildInventoryValuationTable(Document doc, Font hf, Font cf) throws DocumentException {
        List<ProductStockSummaryResponse> items = inventoryService
                .getStockSummary(null, null, true, PageRequest.of(0, 500))
                .getContent();
        PdfPTable table = createTable(new float[]{26f, 16f, 14f, 10f, 10f, 10f, 14f},
                List.of("Product", "Barcode", "Category", "Avail Qty", "Min Thr", "Expired", "Cost Value"), hf);
        BigDecimal totalVal = BigDecimal.ZERO;
        for (ProductStockSummaryResponse item : items) {
            addCell(table, item.productName(), cf, Element.ALIGN_LEFT);
            addCell(table, item.barcode(), cf, Element.ALIGN_LEFT);
            addCell(table, item.categoryName(), cf, Element.ALIGN_LEFT);
            addCell(table, String.valueOf(item.totalAvailableQuantity()), cf, Element.ALIGN_RIGHT);
            addCell(table, String.valueOf(item.minStockThreshold()), cf, Element.ALIGN_RIGHT);
            addCell(table, String.valueOf(item.expiredStockQuantity()), cf, Element.ALIGN_RIGHT);
            addCell(table, item.stockValuationAtCost().toString(), cf, Element.ALIGN_RIGHT);
            totalVal = totalVal.add(item.stockValuationAtCost());
        }
        doc.add(table);
        doc.add(summaryParagraph("Active SKUs: " + items.size() + "   |   Total Sellable Valuation: INR " + totalVal, hf));
    }

    private void buildLowStockTable(Document doc, Font hf, Font cf) throws DocumentException {
        List<ProductStockSummaryResponse> alerts = inventoryService.getLowStockAlerts();
        PdfPTable table = createTable(new float[]{28f, 16f, 18f, 12f, 12f, 14f},
                List.of("Product", "Brand", "Barcode", "Available", "Min Limit", "Status"), hf);
        for (ProductStockSummaryResponse item : alerts) {
            addCell(table, item.productName(), cf, Element.ALIGN_LEFT);
            addCell(table, item.brand(), cf, Element.ALIGN_LEFT);
            addCell(table, item.barcode(), cf, Element.ALIGN_LEFT);
            addCell(table, String.valueOf(item.totalAvailableQuantity()), cf, Element.ALIGN_RIGHT);
            addCell(table, String.valueOf(item.minStockThreshold()), cf, Element.ALIGN_RIGHT);
            addCell(table, item.outOfStock() ? "OUT OF STOCK" : "LOW STOCK", cf, Element.ALIGN_LEFT);
        }
        doc.add(table);
        doc.add(summaryParagraph("Low-Stock SKUs: " + alerts.size(), hf));
    }

    private void buildNearExpiryTable(Document doc, Integer days, Font hf, Font cf) throws DocumentException {
        List<ProductBatchResponse> alerts = inventoryService.getNearExpiryAlerts(days);
        PdfPTable table = createTable(new float[]{26f, 16f, 16f, 14f, 12f, 16f},
                List.of("Product", "Barcode", "Lot Number", "Expiry Date", "Avail Qty", "Selling Price"), hf);
        for (ProductBatchResponse b : alerts) {
            addCell(table, b.productName(), cf, Element.ALIGN_LEFT);
            addCell(table, b.barcode(), cf, Element.ALIGN_LEFT);
            addCell(table, b.lotNumber(), cf, Element.ALIGN_LEFT);
            addCell(table, b.expiryDate().toString(), cf, Element.ALIGN_LEFT);
            addCell(table, String.valueOf(b.availableQuantity()), cf, Element.ALIGN_RIGHT);
            addCell(table, b.sellingPrice().toString(), cf, Element.ALIGN_RIGHT);
        }
        doc.add(table);
        doc.add(summaryParagraph("Near-Expiry Batches: " + alerts.size(), hf));
    }

    private void buildExpiredTable(Document doc, Font hf, Font cf) throws DocumentException {
        List<ProductBatchResponse> alerts = inventoryService.getExpiredStockAlerts();
        PdfPTable table = createTable(new float[]{26f, 16f, 16f, 14f, 12f, 16f},
                List.of("Product", "Barcode", "Lot Number", "Expiry Date", "Expired Qty", "Purchase Cost"), hf);
        for (ProductBatchResponse b : alerts) {
            addCell(table, b.productName(), cf, Element.ALIGN_LEFT);
            addCell(table, b.barcode(), cf, Element.ALIGN_LEFT);
            addCell(table, b.lotNumber(), cf, Element.ALIGN_LEFT);
            addCell(table, b.expiryDate().toString(), cf, Element.ALIGN_LEFT);
            addCell(table, String.valueOf(b.availableQuantity()), cf, Element.ALIGN_RIGHT);
            addCell(table, b.purchaseCost().toString(), cf, Element.ALIGN_RIGHT);
        }
        doc.add(table);
        doc.add(summaryParagraph("Expired Batches Awaiting Write-Off: " + alerts.size(), hf));
    }

    private void buildProfitTable(Document doc, LocalDate start, LocalDate end, Font hf, Font cf) throws DocumentException {
        ProfitReportResponse report = dashboardService.getProfitReport(start, end);
        PdfPTable table = createTable(new float[]{14f, 10f, 16f, 14f, 16f, 15f, 15f},
                List.of("Date", "Sales", "Gross Sales", "Returns", "Net Revenue", "COGS", "Gross Profit"), hf);
        for (DailyProfitPointResponse point : report.dailyBreakdown()) {
            addCell(table, point.date().toString(), cf, Element.ALIGN_LEFT);
            addCell(table, String.valueOf(point.salesCount()), cf, Element.ALIGN_RIGHT);
            addCell(table, point.grossSales().toString(), cf, Element.ALIGN_RIGHT);
            addCell(table, point.returnsAmount().toString(), cf, Element.ALIGN_RIGHT);
            addCell(table, point.netRevenue().toString(), cf, Element.ALIGN_RIGHT);
            addCell(table, point.estimatedCogs().toString(), cf, Element.ALIGN_RIGHT);
            addCell(table, point.grossProfit().toString(), cf, Element.ALIGN_RIGHT);
        }
        doc.add(table);
        doc.add(summaryParagraph(
                "Net Revenue: INR " + report.netRevenue()
                        + "   |   COGS: INR " + report.estimatedCogs()
                        + "   |   Gross Profit: INR " + report.grossProfit(),
                hf
        ));
    }

    private void buildCustomerDuesTable(Document doc, Font hf, Font cf) throws DocumentException {
        List<CustomerDueSummaryResponse> dues = paymentService.listCustomersWithDues();
        PdfPTable table = createTable(new float[]{24f, 16f, 15f, 15f, 15f, 15f},
                List.of("Customer", "Phone", "Net Billed", "Paid", "Open Invoices", "Outstanding Due"), hf);
        BigDecimal total = BigDecimal.ZERO;
        for (CustomerDueSummaryResponse d : dues) {
            addCell(table, d.customerName(), cf, Element.ALIGN_LEFT);
            addCell(table, d.customerPhone(), cf, Element.ALIGN_LEFT);
            addCell(table, d.netBilledAmount().toString(), cf, Element.ALIGN_RIGHT);
            addCell(table, d.totalPaidAmount().toString(), cf, Element.ALIGN_RIGHT);
            addCell(table, String.valueOf(d.openInvoices().size()), cf, Element.ALIGN_RIGHT);
            addCell(table, d.outstandingDue().toString(), cf, Element.ALIGN_RIGHT);
            total = total.add(d.outstandingDue());
        }
        doc.add(table);
        doc.add(summaryParagraph("Customers With Dues: " + dues.size() + "   |   Total Receivables: INR " + total, hf));
    }

    private void buildSupplierPayablesTable(Document doc, Font hf, Font cf) throws DocumentException {
        List<SupplierDueSummaryResponse> dues = paymentService.listSuppliersWithDues();
        PdfPTable table = createTable(new float[]{26f, 18f, 15f, 15f, 12f, 14f},
                List.of("Supplier", "Contact", "Confirmed Purchases", "Paid", "Open Bills", "Payable Due"), hf);
        BigDecimal total = BigDecimal.ZERO;
        for (SupplierDueSummaryResponse d : dues) {
            addCell(table, d.supplierName(), cf, Element.ALIGN_LEFT);
            addCell(table, d.contactNumber(), cf, Element.ALIGN_LEFT);
            addCell(table, d.totalConfirmedPurchases().toString(), cf, Element.ALIGN_RIGHT);
            addCell(table, d.totalPaidAmount().toString(), cf, Element.ALIGN_RIGHT);
            addCell(table, String.valueOf(d.openPurchases().size()), cf, Element.ALIGN_RIGHT);
            addCell(table, d.outstandingPayable().toString(), cf, Element.ALIGN_RIGHT);
            total = total.add(d.outstandingPayable());
        }
        doc.add(table);
        doc.add(summaryParagraph("Suppliers With Payables: " + dues.size() + "   |   Total Payables: INR " + total, hf));
    }

    private PdfPTable createTable(float[] widths, List<String> headers, Font headerFont) throws DocumentException {
        PdfPTable table = new PdfPTable(widths.length);
        table.setWidthPercentage(100);
        table.setWidths(widths);
        for (String h : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(h, headerFont));
            cell.setBackgroundColor(new Color(235, 240, 238));
            cell.setPadding(5f);
            table.addCell(cell);
        }
        return table;
    }

    private void addCell(PdfPTable table, String text, Font font, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "-", font));
        cell.setHorizontalAlignment(alignment);
        cell.setPadding(4f);
        table.addCell(cell);
    }

    private Paragraph summaryParagraph(String text, Font font) {
        Paragraph p = new Paragraph(text, font);
        p.setSpacingBefore(10f);
        return p;
    }

    private boolean usesDateWindow(ReportType type) {
        return type == ReportType.SALES_SUMMARY
                || type == ReportType.PURCHASE_SUMMARY
                || type == ReportType.PROFIT_LOSS;
    }

    private String formatTitle(ReportType type) {
        return switch (type) {
            case SALES_SUMMARY -> "Sales Summary Report";
            case PURCHASE_SUMMARY -> "Purchase Summary Report";
            case INVENTORY_VALUATION -> "Inventory Stock & Valuation Report";
            case LOW_STOCK_ALERTS -> "Low-Stock Alerts Report";
            case NEAR_EXPIRY_ALERTS -> "Near-Expiry Batch Report";
            case EXPIRED_STOCK -> "Expired Stock Report";
            case PROFIT_LOSS -> "Profit & Loss Analytics Report";
            case CUSTOMER_DUES -> "Customer Receivables Report";
            case SUPPLIER_PAYABLES -> "Supplier Payables Report";
        };
    }
}
