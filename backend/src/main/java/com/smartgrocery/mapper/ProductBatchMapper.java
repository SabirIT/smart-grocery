package com.smartgrocery.mapper;

import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.entity.ProductBatch;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
public class ProductBatchMapper {

    private static final int DEFAULT_NEAR_EXPIRY_DAYS = 30;

    public ProductBatchResponse toResponse(ProductBatch batch) {
        return toResponse(batch, DEFAULT_NEAR_EXPIRY_DAYS);
    }

    public ProductBatchResponse toResponse(ProductBatch batch, int nearExpiryDays) {
        LocalDate today = LocalDate.now();
        boolean expired = !batch.getExpiryDate().isAfter(today);
        boolean nearExpiry = !expired && !batch.getExpiryDate().isAfter(today.plusDays(nearExpiryDays));

        return new ProductBatchResponse(
                batch.getId(),
                batch.getProduct().getId(),
                batch.getProduct().getName(),
                batch.getProduct().getBrand(),
                batch.getProduct().getBarcode(),
                batch.getLotNumber(),
                batch.getManufacturingDate(),
                batch.getExpiryDate(),
                batch.getMrp(),
                batch.getSellingPrice(),
                batch.getPurchaseCost(),
                batch.getReceivedQuantity(),
                batch.getAvailableQuantity(),
                batch.getDamagedQuantity(),
                batch.getExpiredQuantity(),
                batch.getReturnedQuantity(),
                batch.getQrToken(),
                batch.isActive(),
                expired,
                nearExpiry,
                batch.getCreatedAt()
        );
    }
}
