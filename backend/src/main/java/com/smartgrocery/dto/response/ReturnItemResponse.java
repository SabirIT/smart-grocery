package com.smartgrocery.dto.response;

import com.smartgrocery.enums.ReturnCondition;

import java.math.BigDecimal;

public record ReturnItemResponse(
        Long id,
        Long saleItemId,
        Long productBatchId,
        Long productId,
        String productName,
        String lotNumber,
        Integer quantity,
        ReturnCondition itemCondition,
        BigDecimal refundAmount
) {
}
