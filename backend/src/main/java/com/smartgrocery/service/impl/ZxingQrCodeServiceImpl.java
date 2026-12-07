package com.smartgrocery.service.impl;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.service.QrCodeService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

@Service
public class ZxingQrCodeServiceImpl implements QrCodeService {

    private static final int MIN_QR_SIZE = 100;
    private static final int MAX_QR_SIZE = 1000;

    @Override
    public byte[] generateQrPng(String content, int sizePx) {
        if (!StringUtils.hasText(content)) {
            throw new BusinessRuleException("INVALID_QR_CONTENT", "QR code content cannot be empty.");
        }
        if (sizePx < MIN_QR_SIZE || sizePx > MAX_QR_SIZE) {
            throw new BusinessRuleException(
                    "INVALID_QR_SIZE",
                    "QR code image size must be between " + MIN_QR_SIZE + " and " + MAX_QR_SIZE + " pixels."
            );
        }

        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 1);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");

            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix bitMatrix = writer.encode(content.trim(), BarcodeFormat.QR_CODE, sizePx, sizePx, hints);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", out);
            return out.toByteArray();
        } catch (WriterException | IOException ex) {
            throw new BusinessRuleException("QR_GENERATION_FAILED", "Failed to generate QR code PNG image.");
        }
    }

    @Override
    public byte[] generateBatchLabelPdf(ProductBatchResponse batch) {
        byte[] qrPng = generateQrPng(batch.qrToken(), 220);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A6, 18, 18, 18, 18);
            PdfWriter.getInstance(document, out);
            document.open();

            Font storeFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.DARK_GRAY);
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, Color.BLACK);
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.DARK_GRAY);
            Font valueFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
            Font tokenFont = FontFactory.getFont(FontFactory.COURIER, 7, Color.GRAY);

            Paragraph header = new Paragraph("SMART GROCERY — BATCH LABEL", storeFont);
            header.setAlignment(Element.ALIGN_CENTER);
            header.setSpacingAfter(6f);
            document.add(header);

            Paragraph productTitle = new Paragraph(batch.productName() + " (" + batch.brand() + ")", titleFont);
            productTitle.setAlignment(Element.ALIGN_CENTER);
            productTitle.setSpacingAfter(8f);
            document.add(productTitle);

            Image qrImage = Image.getInstance(qrPng);
            qrImage.setAlignment(Element.ALIGN_CENTER);
            qrImage.scaleToFit(140f, 140f);
            document.add(qrImage);

            Paragraph tokenPara = new Paragraph("QR Ref: " + batch.qrToken(), tokenFont);
            tokenPara.setAlignment(Element.ALIGN_CENTER);
            tokenPara.setSpacingBefore(4f);
            tokenPara.setSpacingAfter(10f);
            document.add(tokenPara);

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{40f, 60f});

            addRow(table, "Barcode", batch.barcode(), labelFont, valueFont);
            addRow(table, "Lot Number", batch.lotNumber(), labelFont, valueFont);
            addRow(table, "Expiry Date", batch.expiryDate().toString(), labelFont, valueFont);
            addRow(table, "MRP", "INR " + batch.mrp(), labelFont, valueFont);
            addRow(table, "Selling Price", "INR " + batch.sellingPrice(), labelFont, valueFont);

            document.add(table);
            document.close();
            return out.toByteArray();
        } catch (DocumentException | IOException ex) {
            throw new BusinessRuleException("QR_LABEL_PDF_FAILED", "Failed to generate printable QR batch label PDF.");
        }
    }

    private void addRow(PdfPTable table, String key, String value, Font keyFont, Font valueFont) {
        PdfPCell keyCell = new PdfPCell(new Phrase(key, keyFont));
        keyCell.setPadding(4f);
        keyCell.setBorderColor(Color.LIGHT_GRAY);

        PdfPCell valCell = new PdfPCell(new Phrase(value != null ? value : "-", valueFont));
        valCell.setPadding(4f);
        valCell.setBorderColor(Color.LIGHT_GRAY);

        table.addCell(keyCell);
        table.addCell(valCell);
    }
}
