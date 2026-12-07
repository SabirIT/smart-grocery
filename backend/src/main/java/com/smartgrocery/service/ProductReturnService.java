package com.smartgrocery.service;

import com.smartgrocery.dto.request.ProductReturnRequest;
import com.smartgrocery.dto.response.ProductReturnResponse;
import com.smartgrocery.enums.ReturnStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;

public interface ProductReturnService {

    ProductReturnResponse processReturn(ProductReturnRequest request, Long actorUserId);

    Page<ProductReturnResponse> listReturns(
            Long saleId,
            Long customerId,
            ReturnStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            String search,
            Pageable pageable
    );

    ProductReturnResponse getReturnById(Long id);
}
