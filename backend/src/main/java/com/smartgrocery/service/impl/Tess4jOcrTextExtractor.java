package com.smartgrocery.service.impl;

import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.service.OcrTextExtractor;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

@Service
public class Tess4jOcrTextExtractor implements OcrTextExtractor {

    @Value("${app.ocr.tessdata-path:C:/Program Files/Tesseract-OCR/tessdata}")
    private String tessdataPath;

    @Override
    public String extractText(Path imageFilePath) {
        try {
            BufferedImage original = ImageIO.read(imageFilePath.toFile());
            if (original == null) {
                throw new BusinessRuleException("UNREADABLE_IMAGE", "Uploaded file could not be decoded as a valid image.");
            }

            BufferedImage grayscale = toGrayscale(original);

            Tesseract tesseract = new Tesseract();
            tesseract.setDatapath(tessdataPath);
            tesseract.setLanguage("eng");
            tesseract.setOcrEngineMode(1);
            tesseract.setPageSegMode(3);

            return tesseract.doOCR(grayscale);
        } catch (IOException ex) {
            throw new BusinessRuleException("IMAGE_READ_FAILED", "Failed to read image for OCR processing.");
        } catch (TesseractException | UnsatisfiedLinkError | NoClassDefFoundError ex) {
            throw new BusinessRuleException(
                    "OCR_ENGINE_ERROR",
                    "OCR engine could not process this image. Verify Tesseract tessdata installation or enter details manually."
            );
        }
    }

    private BufferedImage toGrayscale(BufferedImage source) {
        BufferedImage grayscale = new BufferedImage(
                source.getWidth(),
                source.getHeight(),
                BufferedImage.TYPE_BYTE_GRAY
        );
        Graphics2D g = grayscale.createGraphics();
        g.drawImage(source, 0, 0, null);
        g.dispose();
        return grayscale;
    }
}
