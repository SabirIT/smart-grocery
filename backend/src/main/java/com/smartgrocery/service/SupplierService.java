package com.smartgrocery.service;

import com.smartgrocery.dto.request.SupplierRequest;
import com.smartgrocery.dto.response.SupplierResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface SupplierService {

    SupplierResponse createSupplier(SupplierRequest request, Long actorUserId);

    Page<SupplierResponse> listSuppliers(String search, Boolean active, Pageable pageable);

    SupplierResponse getSupplierById(Long id);

    SupplierResponse updateSupplier(Long id, SupplierRequest request, Long actorUserId);

    SupplierResponse updateSupplierStatus(Long id, boolean active, Long actorUserId);
}
