package com.smartgrocery.service;

import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;

public interface ImageStorageService {

    StoredImage storeOcrImage(MultipartFile file);

    Path resolveSafePath(String storedRelativePath);

    record StoredImage(
            String relativePath,
            String originalFilename,
            String contentType,
            long fileSizeBytes
    ) {
    }
}
