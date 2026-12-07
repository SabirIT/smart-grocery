package com.smartgrocery.mapper;

import com.smartgrocery.dto.response.PurchaseItemResponse;
import com.smartgrocery.dto.response.PurchaseResponse;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.Purchase;
import com.smartgrocery.entity.PurchaseItem;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class PurchaseMapper {

    public PurchaseResponse toResponse(Purchase purchase) {
        List<PurchaseItemResponse> itemResponses = purchase.getItems().stream()
                .map(this::toItemResponse)
                .toList();

        return new PurchaseResponse(
                purchase.getId(),
                purchase.getPurchaseNumber(),
                purchase.getSupplier().getId(),
                purchase.getSupplier().getName(),
                purchase.getSupplierInvoiceNo(),
                purchase.getPurchaseDate(),
                purchase.getTotalAmount(),
                purchase.getStatus(),
                purchase.getNotes(),
                purchase.getCreatedBy().getId(),
                purchase.getCreatedBy().getUsername(),
                purchase.getCreatedAt(),
                itemResponses
        );
    }

    private PurchaseItemResponse toItemResponse(PurchaseItem item) {
        ProductBatch batch = item.getProductBatch();
        Product product = batch.getProduct();
        return new PurchaseItemResponse(
                item.getId(),
                batch.getId(),
                product.getId(),
                product.getName(),
                product.getBarcode(),
                batch.getLotNumber(),
                batch.getExpiryDate(),
                batch.getMrp(),
                batch.getSellingPrice(),
                item.getQuantity(),
                item.getUnitCost(),
                item.getLineTotal()
        );
    }
}
