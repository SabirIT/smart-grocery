package com.smartgrocery.service;

import com.smartgrocery.dto.request.CustomerRequest;
import com.smartgrocery.dto.response.CustomerResponse;
import com.smartgrocery.entity.Customer;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.CustomerMapper;
import com.smartgrocery.repository.CustomerRepository;
import com.smartgrocery.service.impl.CustomerServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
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
class CustomerServiceImplTest {

    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private AuditLogService auditLogService;

    private CustomerServiceImpl customerService;

    @BeforeEach
    void setUp() {
        customerService = new CustomerServiceImpl(
                customerRepository,
                new CustomerMapper(),
                auditLogService
        );
    }

    @Test
    void createCustomer_succeedsWithDefaultRegistrationDate() {
        CustomerRequest request = new CustomerRequest("  Aarav Mehta  ", " 9876543210 ", " 42 Lake View ", null);

        when(customerRepository.existsByPhone("9876543210")).thenReturn(false);
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> {
            Customer c = inv.getArgument(0);
            c.setId(1L);
            c.setCreatedAt(Instant.now());
            c.setUpdatedAt(Instant.now());
            return c;
        });

        CustomerResponse res = customerService.createCustomer(request, 2L);

        assertEquals(1L, res.id());
        assertEquals("Aarav Mehta", res.name());
        assertEquals("9876543210", res.phone());
        assertEquals(LocalDate.now(), res.registrationDate());
        assertTrue(res.active());
        verify(auditLogService).record(eq(2L), eq("CUSTOMER_CREATED"), eq("Customer"), eq(1L), any());
    }

    @Test
    void createCustomer_rejectsDuplicatePhone() {
        CustomerRequest request = new CustomerRequest("Aarav Mehta", "9876543210", null, null);
        when(customerRepository.existsByPhone("9876543210")).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> customerService.createCustomer(request, 2L));
        verify(customerRepository, never()).save(any());
    }

    @Test
    void createCustomer_rejectsFutureRegistrationDate() {
        CustomerRequest request = new CustomerRequest(
                "Aarav Mehta", "9876543210", null, LocalDate.now().plusDays(1)
        );
        when(customerRepository.existsByPhone("9876543210")).thenReturn(false);

        assertThrows(BusinessRuleException.class, () -> customerService.createCustomer(request, 2L));
        verify(customerRepository, never()).save(any());
    }

    @Test
    void updateCustomer_rejectsPhoneCollisionWithAnotherCustomer() {
        Customer existing = Customer.builder()
                .id(5L)
                .name("Neha")
                .phone("9000000000")
                .registrationDate(LocalDate.now().minusMonths(2))
                .build();
        CustomerRequest request = new CustomerRequest("Neha", "9876543210", null, null);

        when(customerRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(customerRepository.existsByPhoneAndIdNot("9876543210", 5L)).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> customerService.updateCustomer(5L, request, 1L));
    }

    @Test
    void getCustomerByPhone_throws404WhenMissing() {
        when(customerRepository.findByPhone("9999999999")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> customerService.getCustomerByPhone("9999999999"));
    }

    @Test
    void updateCustomerStatus_deactivatesAndAudits() {
        Customer existing = Customer.builder()
                .id(5L)
                .name("Neha")
                .phone("9000000000")
                .registrationDate(LocalDate.now().minusMonths(2))
                .active(true)
                .build();

        when(customerRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));

        CustomerResponse res = customerService.updateCustomerStatus(5L, false, 1L);

        assertFalse(res.active());
        verify(auditLogService).record(eq(1L), eq("CUSTOMER_DEACTIVATED"), eq("Customer"), eq(5L), any());
    }
}
