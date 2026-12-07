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
import com.smartgrocery.dto.response.SaleItemResponse;
import com.smartgrocery.dto.response.SaleResponse;
import com.smartgrocery.dto.response.StoreSettingResponse;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.service.SaleReceiptPdfService;
import com.smartgrocery.service.StoreSettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@Service
@RequiredArgsConstructor
public class OpenPdfSaleReceiptServiceImpl implements SaleReceiptPdfService {

    private static final DateTimeFormatter DATE_TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final StoreSettingService storeSettingService;

    @Override
    public byte[] generateInvoicePdf(SaleResponse sale) {
        StoreSettingResponse settings = storeSettingService.getSettings();

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 30, 30, 30, 30);
            PdfWriter.getInstance(document, out);
            document.open();

            Font storeFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, Color.BLACK);
            Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);

            Paragraph storeTitle = new Paragraph(settings.storeName(), storeFont);
            storeTitle.setAlignment(Element.ALIGN_CENTER);
            document.add(storeTitle);

            if (StringUtils.hasText(settings.address())) {
                Paragraph addr = new Paragraph(settings.address(), subFont);
                addr.setAlignment(Element.ALIGN_CENTER);
                document.add(addr);
            }

            StringBuilder contactLine = new StringBuilder();
            if (StringUtils.hasText(settings.phone())) {
                contactLine.append("Phone: ").append(settings.phone());
            }
            if (StringUtils.hasText(settings.gstin())) {
                if (!contactLine.isEmpty()) {
                    contactLine.append("  |  ");
                }
                contactLine.append("GSTIN: ").append(settings.gstin());
            }
            if (!contactLine.isEmpty()) {
                Paragraph contact = new Paragraph(contactLine.toString(), subFont);
                contact.setAlignment(Element.ALIGN_CENTER);
                contact.setSpacingAfter(10f);
                document.add(contact);
            }

            Paragraph invHeader = new Paragraph("TAX INVOICE (MRP-Inclusive GST)", boldFont);
            invHeader.setAlignment(Element.ALIGN_CENTER);
            invHeader.setSpacingBefore(6f);
            invHeader.setSpacingAfter(10f);
            document.add(invHeader);

            PdfPTable metaTable = new PdfPTable(2);
            metaTable.setWidthPercentage(100);
            metaTable.setSpacingAfter(12f);
            addMetaCell(metaTable, "Invoice No: " + sale.invoiceNumber(), bodyFont);
            addMetaCell(metaTable, "Date: " + DATE_TIME_FMT.format(sale.saleDate()), bodyFont);
            addMetaCell(metaTable, "Customer: " + sale.customerName()
                    + (sale.customerPhone() != null ? " (" + sale.customerPhone() + ")" : ""), bodyFont);
            addMetaCell(metaTable, "Cashier: " + sale.cashierUsername(), bodyFont);
            document.add(metaTable);

            PdfPTable itemsTable = new PdfPTable(7);
            itemsTable.setWidthPercentage(100);
            itemsTable.setWidths(new float[]{28f, 14f, 8f, 12f, 12f, 12f, 14f});

            addHeaderCell(itemsTable, "Item", boldFont);
            addHeaderCell(itemsTable, "Lot", boldFont);
            addHeaderCell(itemsTable, "Qty", boldFont);
            addHeaderCell(itemsTable, "Price", boldFont);
            addHeaderCell(itemsTable, "Disc", boldFont);
            addHeaderCell(itemsTable, "GST", boldFont);
            addHeaderCell(itemsTable, "Total", boldFont);

            for (SaleItemResponse item : sale.items()) {
                addBodyCell(itemsTable, item.productName(), bodyFont, Element.ALIGN_LEFT);
                addBodyCell(itemsTable, item.lotNumber(), bodyFont, Element.ALIGN_LEFT);
                addBodyCell(itemsTable, String.valueOf(item.quantity()), bodyFont, Element.ALIGN_RIGHT);
                addBodyCell(itemsTable, item.unitSellingPrice().toString(), bodyFont, Element.ALIGN_RIGHT);
                addBodyCell(itemsTable, item.discountAmount().toString(), bodyFont, Element.ALIGN_RIGHT);
                addBodyCell(itemsTable, item.taxAmount() + " (" + item.taxRateSnapshot() + "%)", bodyFont, Element.ALIGN_RIGHT);
                addBodyCell(itemsTable, item.lineTotal().toString(), bodyFont, Element.ALIGN_RIGHT);
            }
            document.add(itemsTable);

            PdfPTable totalsTable = new PdfPTable(2);
            totalsTable.setWidthPercentage(45);
            totalsTable.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totalsTable.setSpacingBefore(12f);

            addTotalRow(totalsTable, "Subtotal", "INR " + sale.subtotal(), bodyFont);
            addTotalRow(totalsTable, "Discount", "INR " + sale.discountAmount(), bodyFont);
            addTotalRow(totalsTable, "Included GST", "INR " + sale.taxAmount(), bodyFont);
            addTotalRow(totalsTable, "Grand Total", "INR " + sale.grandTotal(), boldFont);
            addTotalRow(totalsTable, "Paid", "INR " + sale.paidAmount(), bodyFont);
            addTotalRow(totalsTable, "Balance Due", "INR " + sale.dueAmount(), boldFont);
            document.add(totalsTable);

            Paragraph footer = new Paragraph("Thank you for shopping with us!", subFont);
            footer.setAlignment(Element.ALIGN_CENTER);
            footer.setSpacingBefore(18f);
            document.add(footer);

            document.close();
            return out.toByteArray();
        } catch (DocumentException | IOException ex) {
            throw new BusinessRuleException("INVOICE_PDF_FAILED", "Failed to generate PDF invoice receipt.");
        }
    }

    private void addMetaCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorder(PdfPCell.NO_BORDER);
        cell.setPadding(3f);
        table.addCell(cell);
    }

    private void addHeaderCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(new Color(240, 244, 242));
        cell.setPadding(5f);
        table.addCell(cell);
    }

    private void addBodyCell(PdfPTable table, String text, Font font, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "-", font));
        cell.setHorizontalAlignment(alignment);
        cell.setPadding(5f);
        table.addCell(cell);
    }

    private void addTotalRow(PdfPTable table, String label, String val, Font font) {
        PdfPCell lCell = new PdfPCell(new Phrase(label, font));
        lCell.setBorder(PdfPCell.NO_BORDER);
        lCell.setPadding(3f);

        PdfPCell vCell = new PdfPCell(new Phrase(val, font));
        vCell.setBorder(PdfPCell.NO_BORDER);
        vCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        vCell.setPadding(3f);

        table.addCell(lCell);
        table.addCell(vCell);
    }
}
