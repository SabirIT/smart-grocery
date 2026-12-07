package com.smartgrocery.service;

import com.smartgrocery.dto.request.SupplierRequest;
import com.smartgrocery.dto.response.SupplierResponse;
import com.smartgrocery.entity.Supplier;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.SupplierMapper;
import com.smartgrocery.repository.SupplierRepository;
import com.smartgrocery.service.impl.SupplierServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierServiceImplTest {

    @Mock
    private SupplierRepository supplierRepository;

    @Mock
    private AuditLogService auditLogService;

    private SupplierServiceImpl supplierService;

    @BeforeEach
    void setUp() {
        supplierService = new SupplierServiceImpl(
                supplierRepository,
                new SupplierMapper(),
                auditLogService
        );
    }

    @Test
    void createSupplier_succeedsAndNormalizesFields() {
        SupplierRequest request = new SupplierRequest(
                "  Metro Wholesale Foods  ",
                " 9876543210 ",
                " ORDERS@METRO.COM ",
                "  APMC Market Yard  "
        );

        when(supplierRepository.existsByContactNumber("9876543210")).thenReturn(false);
        when(supplierRepository.save(any(Supplier.class))).thenAnswer(inv -> {
            Supplier s = inv.getArgument(0);
            s.setId(1L);
            s.setCreatedAt(Instant.now());
            s.setUpdatedAt(Instant.now());
            return s;
        });

        SupplierResponse response = supplierService.createSupplier(request, 1L);

        assertEquals(1L, response.id());
        assertEquals("Metro Wholesale Foods", response.name());
        assertEquals("orders@metro.com", response.email());
        assertTrue(response.active());
        verify(auditLogService).record(eq(1L), eq("SUPPLIER_CREATED"), eq("Supplier"), eq(1L), any());
    }

    @Test
    void createSupplier_rejectsDuplicateContactNumber() {
        SupplierRequest request = new SupplierRequest("Metro", "9876543210", null, null);
        when(supplierRepository.existsByContactNumber("9876543210")).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> supplierService.createSupplier(request, 1L));
        verify(supplierRepository, never()).save(any());
    }

    @Test
    void updateSupplier_rejectsContactCollisionWithOtherSupplier() {
        Supplier existing = Supplier.builder().id(5L).name("Alpha").contactNumber("9999999999").build();
        SupplierRequest request = new SupplierRequest("Alpha", "9876543210", null, null);

        when(supplierRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(supplierRepository.existsByContactNumberAndIdNot("9876543210", 5L)).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> supplierService.updateSupplier(5L, request, 1L));
    }

    @Test
    void getSupplierById_throws404WhenMissing() {
        when(supplierRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> supplierService.getSupplierById(99L));
    }

    @Test
    void updateSupplierStatus_deactivatesAndAudits() {
        Supplier existing = Supplier.builder()
                .id(5L)
                .name("Alpha Distributors")
                .contactNumber("9999999999")
                .active(true)
                .build();

        when(supplierRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(supplierRepository.save(any(Supplier.class))).thenAnswer(inv -> inv.getArgument(0));

        SupplierResponse res = supplierService.updateSupplierStatus(5L, false, 1L);

        assertFalse(res.active());
        verify(auditLogService).record(eq(1L), eq("SUPPLIER_DEACTIVATED"), eq("Supplier"), eq(5L), any());
    }
}
