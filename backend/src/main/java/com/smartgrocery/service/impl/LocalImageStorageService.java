package com.smartgrocery.service.impl;

import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.service.ImageStorageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;

@Service
public class LocalImageStorageService implements ImageStorageService {

    private static final long MAX_FILE_SIZE_BYTES = 5L * 1024L * 1024L;

    private static final Map<String, String> ALLOWED_MIME_EXTENSIONS = Map.of(
            "image/jpeg", ".jpg",
            "image/jpg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp"
    );

    private final Path baseUploadDir;

    public LocalImageStorageService(@Value("${app.storage.upload-dir:./uploads}") String uploadDir) {
        this.baseUploadDir = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @Override
    public StoredImage storeOcrImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("EMPTY_FILE", "Please select a packaging image to upload.");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BusinessRuleException("FILE_TOO_LARGE", "Image file size cannot exceed 5 MB.");
        }

        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase() : "";
        String extension = ALLOWED_MIME_EXTENSIONS.get(contentType);
        if (extension == null) {
            throw new BusinessRuleException(
                    "UNSUPPORTED_FILE_TYPE",
                    "Only JPEG, PNG, and WebP images are supported."
            );
        }

        // Verify actual image header/content rather than trusting extension or MIME alone
        try (InputStream probeStream = file.getInputStream()) {
            BufferedImage decoded = ImageIO.read(probeStream);
            if (decoded == null && !"image/webp".equals(contentType)) {
                throw new BusinessRuleException("INVALID_IMAGE_CONTENT", "Uploaded file is not a valid readable image.");
            }
        } catch (IOException ex) {
            throw new BusinessRuleException("INVALID_IMAGE_CONTENT", "Failed to read uploaded image stream.");
        }

        try {
            Path ocrDir = baseUploadDir.resolve("ocr").normalize();
            if (!ocrDir.startsWith(baseUploadDir)) {
                throw new BusinessRuleException("INVALID_STORAGE_PATH", "Invalid upload directory configuration.");
            }
            Files.createDirectories(ocrDir);

            String safeFileName = UUID.randomUUID() + extension;
            Path targetPath = ocrDir.resolve(safeFileName).normalize();
            if (!targetPath.startsWith(ocrDir)) {
                throw new BusinessRuleException("INVALID_STORAGE_PATH", "Resolved path escapes upload directory.");
            }

            try (InputStream copyStream = file.getInputStream()) {
                Files.copy(copyStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }

            String originalName = sanitizeOriginalFilename(file.getOriginalFilename());
            return new StoredImage(
                    "ocr/" + safeFileName,
                    originalName,
                    contentType,
                    file.getSize()
            );
        } catch (IOException ex) {
            throw new BusinessRuleException("FILE_STORAGE_FAILED", "Could not store uploaded packaging image.");
        }
    }

    @Override
    public Path resolveSafePath(String storedRelativePath) {
        Path resolved = baseUploadDir.resolve(storedRelativePath).normalize();
        if (!resolved.startsWith(baseUploadDir)) {
            throw new BusinessRuleException("INVALID_STORAGE_PATH", "Invalid file path requested.");
        }
        return resolved;
    }

    private String sanitizeOriginalFilename(String rawFilename) {
        String cleaned = StringUtils.hasText(rawFilename) ? Paths.get(rawFilename).getFileName().toString() : "upload.jpg";
        return cleaned.length() <= 180 ? cleaned : cleaned.substring(0, 180);
    }
}
