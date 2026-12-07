package com.smartgrocery.service;

import com.smartgrocery.dto.request.ProductBatchRequest;
import com.smartgrocery.dto.response.ProductBatchResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface ProductBatchService {

    ProductBatchResponse createBatch(ProductBatchRequest request, Long actorUserId);

    Page<ProductBatchResponse> listBatches(Long productId, Integer expiringDays, Boolean active, Pageable pageable);

    ProductBatchResponse getBatchById(Long id);

    ProductBatchResponse getBatchByQrToken(String qrToken);

    List<ProductBatchResponse> getEligibleFefoBatches(Long productId);

    ProductBatchResponse updateBatchStatus(Long id, boolean active, Long actorUserId);

    ProductBatchResponse regenerateQrToken(Long id, Long actorUserId);
}
