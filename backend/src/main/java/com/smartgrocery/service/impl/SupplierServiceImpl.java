package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.SupplierRequest;
import com.smartgrocery.dto.response.SupplierResponse;
import com.smartgrocery.entity.Supplier;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.SupplierMapper;
import com.smartgrocery.repository.SupplierRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.SupplierService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class SupplierServiceImpl implements SupplierService {

    private final SupplierRepository supplierRepository;
    private final SupplierMapper supplierMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public SupplierResponse createSupplier(SupplierRequest request, Long actorUserId) {
        String contact = request.contactNumber().trim();
        if (supplierRepository.existsByContactNumber(contact)) {
            throw new DuplicateResourceException("A supplier with contact number '" + contact + "' already exists.");
        }

        Supplier supplier = Supplier.builder()
                .name(request.name().trim())
                .contactNumber(contact)
                .email(trimLowerOrNull(request.email()))
                .address(trimOrNull(request.address()))
                .active(true)
                .build();

        Supplier saved = supplierRepository.save(supplier);
        auditLogService.record(
                actorUserId,
                "SUPPLIER_CREATED",
                "Supplier",
                saved.getId(),
                "Created supplier '" + saved.getName() + "'"
        );
        return supplierMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SupplierResponse> listSuppliers(String search, Boolean active, Pageable pageable) {
        String trimmedSearch = StringUtils.hasText(search) ? search.trim() : null;
        return supplierRepository.searchSuppliers(trimmedSearch, active, pageable)
                .map(supplierMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public SupplierResponse getSupplierById(Long id) {
        return supplierMapper.toResponse(requireSupplier(id));
    }

    @Override
    @Transactional
    public SupplierResponse updateSupplier(Long id, SupplierRequest request, Long actorUserId) {
        Supplier existing = requireSupplier(id);
        String contact = request.contactNumber().trim();

        if (supplierRepository.existsByContactNumberAndIdNot(contact, id)) {
            throw new DuplicateResourceException("Another supplier already uses contact number '" + contact + "'.");
        }

        existing.setName(request.name().trim());
        existing.setContactNumber(contact);
        existing.setEmail(trimLowerOrNull(request.email()));
        existing.setAddress(trimOrNull(request.address()));

        Supplier saved = supplierRepository.save(existing);
        auditLogService.record(
                actorUserId,
                "SUPPLIER_UPDATED",
                "Supplier",
                saved.getId(),
                "Updated supplier '" + saved.getName() + "'"
        );
        return supplierMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public SupplierResponse updateSupplierStatus(Long id, boolean active, Long actorUserId) {
        Supplier existing = requireSupplier(id);
        existing.setActive(active);
        Supplier saved = supplierRepository.save(existing);

        auditLogService.record(
                actorUserId,
                active ? "SUPPLIER_ACTIVATED" : "SUPPLIER_DEACTIVATED",
                "Supplier",
                saved.getId(),
                "Updated supplier active status to " + active
        );
        return supplierMapper.toResponse(saved);
    }

    private Supplier requireSupplier(Long id) {
        return supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with id: " + id));
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String trimLowerOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim().toLowerCase() : null;
    }
}
