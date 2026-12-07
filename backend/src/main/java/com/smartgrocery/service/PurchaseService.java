package com.smartgrocery.service;

import com.smartgrocery.dto.request.PurchaseRequest;
import com.smartgrocery.dto.response.PurchaseResponse;
import com.smartgrocery.enums.PurchaseStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;

public interface PurchaseService {

    PurchaseResponse createPurchase(PurchaseRequest request, Long actorUserId);

    Page<PurchaseResponse> listPurchases(
            Long supplierId,
            PurchaseStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            String search,
            Pageable pageable
    );

    PurchaseResponse getPurchaseById(Long id);

    PurchaseResponse confirmPurchase(Long id, Long actorUserId);

    PurchaseResponse cancelPurchase(Long id, Long actorUserId);
}
