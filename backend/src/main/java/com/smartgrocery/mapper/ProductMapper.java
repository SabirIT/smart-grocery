package com.smartgrocery.mapper;

import com.smartgrocery.dto.response.ProductResponse;
import com.smartgrocery.entity.Product;
import org.springframework.stereotype.Component;

@Component
public class ProductMapper {

    public ProductResponse toResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getCategory().getId(),
                product.getCategory().getName(),
                product.getName(),
                product.getBrand(),
                product.getBarcode(),
                product.getDescription(),
                product.getUnit(),
                product.getTaxRate(),
                product.getMinStockThreshold(),
                product.getImagePath(),
                product.isActive(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
