package com.smartgrocery.service;

import com.smartgrocery.dto.request.StockAdjustmentRequest;
import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.dto.response.ProductStockSummaryResponse;
import com.smartgrocery.dto.response.StockMovementResponse;
import com.smartgrocery.enums.StockMovementType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;

public interface InventoryService {

    Page<ProductStockSummaryResponse> getStockSummary(
            String search,
            Long categoryId,
            Boolean activeOnly,
            Pageable pageable
    );

    List<ProductStockSummaryResponse> getLowStockAlerts();

    List<ProductBatchResponse> getNearExpiryAlerts(Integer days);

    List<ProductBatchResponse> getExpiredStockAlerts();

    StockMovementResponse adjustStock(StockAdjustmentRequest request, Long actorUserId);

    Page<StockMovementResponse> listMovements(
            Long batchId,
            Long productId,
            StockMovementType movementType,
            LocalDate fromDate,
            LocalDate toDate,
            Pageable pageable
    );
}
