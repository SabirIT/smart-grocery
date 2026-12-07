package com.smartgrocery.service;

import com.smartgrocery.dto.request.CustomerRequest;
import com.smartgrocery.dto.response.CustomerResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CustomerService {

    CustomerResponse createCustomer(CustomerRequest request, Long actorUserId);

    Page<CustomerResponse> listCustomers(String search, Boolean active, Pageable pageable);

    CustomerResponse getCustomerById(Long id);

    CustomerResponse getCustomerByPhone(String phone);

    CustomerResponse updateCustomer(Long id, CustomerRequest request, Long actorUserId);

    CustomerResponse updateCustomerStatus(Long id, boolean active, Long actorUserId);
}
