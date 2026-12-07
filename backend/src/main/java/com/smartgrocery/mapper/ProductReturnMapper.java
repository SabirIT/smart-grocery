package com.smartgrocery.mapper;

import com.smartgrocery.dto.response.ProductReturnResponse;
import com.smartgrocery.dto.response.ReturnItemResponse;
import com.smartgrocery.entity.Customer;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.ProductReturn;
import com.smartgrocery.entity.ReturnItem;
import com.smartgrocery.entity.Sale;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ProductReturnMapper {

    public ProductReturnResponse toResponse(ProductReturn productReturn) {
        Sale sale = productReturn.getSale();
        Customer customer = sale.getCustomer();

        List<ReturnItemResponse> itemResponses = productReturn.getItems().stream()
                .map(this::toItemResponse)
                .toList();

        return new ProductReturnResponse(
                productReturn.getId(),
                productReturn.getReturnNumber(),
                sale.getId(),
                sale.getInvoiceNumber(),
                customer != null ? customer.getId() : null,
                customer != null ? customer.getName() : "Walk-in Customer",
                productReturn.getProcessedBy().getId(),
                productReturn.getProcessedBy().getUsername(),
                productReturn.getTotalRefundAmount(),
                productReturn.getReason(),
                productReturn.getStatus(),
                productReturn.getReturnDate(),
                itemResponses
        );
    }

    private ReturnItemResponse toItemResponse(ReturnItem item) {
        ProductBatch batch = item.getSaleItem().getProductBatch();
        return new ReturnItemResponse(
                item.getId(),
                item.getSaleItem().getId(),
                batch.getId(),
                batch.getProduct().getId(),
                batch.getProduct().getName(),
                batch.getLotNumber(),
                item.getQuantity(),
                item.getItemCondition(),
                item.getRefundAmount()
        );
    }
}
