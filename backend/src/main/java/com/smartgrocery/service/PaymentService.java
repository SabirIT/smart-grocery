package com.smartgrocery.service;

import com.smartgrocery.dto.request.CustomerPaymentRequest;
import com.smartgrocery.dto.request.SupplierPaymentRequest;
import com.smartgrocery.dto.response.CustomerDueSummaryResponse;
import com.smartgrocery.dto.response.PaymentResponse;
import com.smartgrocery.dto.response.SupplierDueSummaryResponse;
import com.smartgrocery.enums.PartyType;
import com.smartgrocery.enums.PaymentDirection;
import com.smartgrocery.enums.PaymentMethod;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;

public interface PaymentService {

    PaymentResponse recordCustomerPayment(CustomerPaymentRequest request, Long actorUserId);

    PaymentResponse recordSupplierPayment(SupplierPaymentRequest request, Long actorUserId);

    CustomerDueSummaryResponse getCustomerDueSummary(Long customerId);

    List<CustomerDueSummaryResponse> listCustomersWithDues();

    SupplierDueSummaryResponse getSupplierDueSummary(Long supplierId);

    List<SupplierDueSummaryResponse> listSuppliersWithDues();

    List<PaymentResponse> getCustomerPaymentHistory(Long customerId);

    Page<PaymentResponse> listPayments(
            PartyType partyType,
            PaymentDirection direction,
            Long customerId,
            Long supplierId,
            PaymentMethod paymentMethod,
            LocalDate fromDate,
            LocalDate toDate,
            Pageable pageable
    );
}
