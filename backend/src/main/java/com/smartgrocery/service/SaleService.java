package com.smartgrocery.service;

import com.smartgrocery.dto.request.SaleRequest;
import com.smartgrocery.dto.response.SaleResponse;
import com.smartgrocery.enums.SaleStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;

public interface SaleService {

    SaleResponse createSale(SaleRequest request, Long actorUserId);

    Page<SaleResponse> listSales(
            Long customerId,
            Long cashierId,
            SaleStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            String search,
            Pageable pageable
    );

    SaleResponse getSaleById(Long id);

    SaleResponse getSaleByInvoiceNumber(String invoiceNumber);
}
