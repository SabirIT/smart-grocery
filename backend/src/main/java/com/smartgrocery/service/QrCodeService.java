package com.smartgrocery.service;

import com.smartgrocery.dto.response.ProductBatchResponse;

public interface QrCodeService {

    byte[] generateQrPng(String content, int sizePx);

    byte[] generateBatchLabelPdf(ProductBatchResponse batch);
}
