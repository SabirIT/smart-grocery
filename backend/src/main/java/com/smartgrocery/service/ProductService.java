package com.smartgrocery.service;

import com.smartgrocery.dto.request.ProductRequest;
import com.smartgrocery.dto.response.ProductResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ProductService {

    ProductResponse createProduct(ProductRequest request, Long actorUserId);

    Page<ProductResponse> listProducts(String search, Long categoryId, Boolean active, Pageable pageable);

    ProductResponse getProductById(Long id);

    ProductResponse getProductByBarcode(String barcode);

    ProductResponse updateProduct(Long id, ProductRequest request, Long actorUserId);

    ProductResponse updateProductStatus(Long id, boolean active, Long actorUserId);
}
