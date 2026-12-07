package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.CustomerRequest;
import com.smartgrocery.dto.response.CustomerResponse;
import com.smartgrocery.entity.Customer;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.CustomerMapper;
import com.smartgrocery.repository.CustomerRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class CustomerServiceImpl implements CustomerService {

    private final CustomerRepository customerRepository;
    private final CustomerMapper customerMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public CustomerResponse createCustomer(CustomerRequest request, Long actorUserId) {
        String phone = request.phone().trim();
        if (customerRepository.existsByPhone(phone)) {
            throw new DuplicateResourceException("A customer with phone number '" + phone + "' already exists.");
        }

        LocalDate registrationDate = request.registrationDate() != null
                ? request.registrationDate()
                : LocalDate.now();
        validateRegistrationDate(registrationDate);

        Customer customer = Customer.builder()
                .name(request.name().trim())
                .phone(phone)
                .address(trimOrNull(request.address()))
                .registrationDate(registrationDate)
                .active(true)
                .build();

        Customer saved = customerRepository.save(customer);
        auditLogService.record(
                actorUserId,
                "CUSTOMER_CREATED",
                "Customer",
                saved.getId(),
                "Registered customer '" + saved.getName() + "' (" + saved.getPhone() + ")"
        );
        return customerMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CustomerResponse> listCustomers(String search, Boolean active, Pageable pageable) {
        String trimmedSearch = StringUtils.hasText(search) ? search.trim() : null;
        return customerRepository.searchCustomers(trimmedSearch, active, pageable)
                .map(customerMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponse getCustomerById(Long id) {
        return customerMapper.toResponse(requireCustomer(id));
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponse getCustomerByPhone(String phone) {
        String normalizedPhone = phone != null ? phone.trim() : "";
        Customer customer = customerRepository.findByPhone(normalizedPhone)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer not found with phone number: " + normalizedPhone));
        return customerMapper.toResponse(customer);
    }

    @Override
    @Transactional
    public CustomerResponse updateCustomer(Long id, CustomerRequest request, Long actorUserId) {
        Customer existing = requireCustomer(id);
        String phone = request.phone().trim();

        if (customerRepository.existsByPhoneAndIdNot(phone, id)) {
            throw new DuplicateResourceException("Another customer already uses phone number '" + phone + "'.");
        }

        if (request.registrationDate() != null) {
            validateRegistrationDate(request.registrationDate());
            existing.setRegistrationDate(request.registrationDate());
        }

        existing.setName(request.name().trim());
        existing.setPhone(phone);
        existing.setAddress(trimOrNull(request.address()));

        Customer saved = customerRepository.save(existing);
        auditLogService.record(
                actorUserId,
                "CUSTOMER_UPDATED",
                "Customer",
                saved.getId(),
                "Updated customer '" + saved.getName() + "'"
        );
        return customerMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public CustomerResponse updateCustomerStatus(Long id, boolean active, Long actorUserId) {
        Customer existing = requireCustomer(id);
        existing.setActive(active);
        Customer saved = customerRepository.save(existing);

        auditLogService.record(
                actorUserId,
                active ? "CUSTOMER_ACTIVATED" : "CUSTOMER_DEACTIVATED",
                "Customer",
                saved.getId(),
                "Updated customer active status to " + active
        );
        return customerMapper.toResponse(saved);
    }

    private Customer requireCustomer(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with id: " + id));
    }

    private void validateRegistrationDate(LocalDate registrationDate) {
        if (registrationDate.isAfter(LocalDate.now())) {
            throw new BusinessRuleException(
                    "INVALID_REGISTRATION_DATE",
                    "Customer registration date cannot be in the future."
            );
        }
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
