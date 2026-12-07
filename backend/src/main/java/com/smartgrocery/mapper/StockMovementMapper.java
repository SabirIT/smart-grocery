package com.smartgrocery.mapper;

import com.smartgrocery.dto.response.StockMovementResponse;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.StockMovement;
import org.springframework.stereotype.Component;

@Component
public class StockMovementMapper {

    public StockMovementResponse toResponse(StockMovement movement) {
        ProductBatch batch = movement.getProductBatch();
        Product product = batch.getProduct();
        return new StockMovementResponse(
                movement.getId(),
                batch.getId(),
                product.getId(),
                product.getName(),
                product.getBarcode(),
                batch.getLotNumber(),
                movement.getMovementType(),
                movement.getQuantityDelta(),
                movement.getBalanceAfter(),
                movement.getReferenceType(),
                movement.getReferenceId(),
                movement.getRemarks(),
                movement.getPerformedBy().getId(),
                movement.getPerformedBy().getUsername(),
                movement.getCreatedAt()
        );
    }
}
