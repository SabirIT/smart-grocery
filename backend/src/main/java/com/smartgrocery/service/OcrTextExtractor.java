package com.smartgrocery.service;

import java.nio.file.Path;

public interface OcrTextExtractor {
    String extractText(Path imageFilePath);
}
