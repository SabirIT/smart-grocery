package com.smartgrocery.mapper;

import com.smartgrocery.dto.response.SaleItemResponse;
import com.smartgrocery.dto.response.SaleResponse;
import com.smartgrocery.entity.Customer;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.Sale;
import com.smartgrocery.entity.SaleItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Component
public class SaleMapper {

    public SaleResponse toResponse(Sale sale, BigDecimal allocatedPaidAmount) {
        Customer customer = sale.getCustomer();
        BigDecimal grandTotal = sale.getGrandTotal().setScale(2, RoundingMode.HALF_UP);

        BigDecimal paidAmount;
        BigDecimal dueAmount;
        if (customer == null) {
            paidAmount = grandTotal;
            dueAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        } else {
            BigDecimal allocated = allocatedPaidAmount != null
                    ? allocatedPaidAmount.setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            paidAmount = allocated.min(grandTotal);
            dueAmount = grandTotal.subtract(paidAmount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        }

        List<SaleItemResponse> itemResponses = sale.getItems().stream()
                .map(this::toItemResponse)
                .toList();

        return new SaleResponse(
                sale.getId(),
                sale.getInvoiceNumber(),
                sale.getIdempotencyKey(),
                customer != null ? customer.getId() : null,
                customer != null ? customer.getName() : "Walk-in Customer",
                customer != null ? customer.getPhone() : null,
                sale.getCashier().getId(),
                sale.getCashier().getUsername(),
                sale.getSubtotal(),
                sale.getDiscountAmount(),
                sale.getTaxAmount(),
                grandTotal,
                paidAmount,
                dueAmount,
                sale.getSaleStatus(),
                sale.getSaleDate(),
                itemResponses
        );
    }

    private SaleItemResponse toItemResponse(SaleItem item) {
        ProductBatch batch = item.getProductBatch();
        Product product = batch.getProduct();
        return new SaleItemResponse(
                item.getId(),
                batch.getId(),
                product.getId(),
                product.getName(),
                product.getBarcode(),
                batch.getLotNumber(),
                batch.getExpiryDate(),
                item.getQuantity(),
                item.getUnitMrp(),
                item.getUnitSellingPrice(),
                item.getTaxRateSnapshot(),
                item.getDiscountAmount(),
                item.getTaxAmount(),
                item.getLineTotal()
        );
    }
}
