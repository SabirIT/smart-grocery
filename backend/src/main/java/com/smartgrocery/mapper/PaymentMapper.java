package com.smartgrocery.mapper;

import com.smartgrocery.dto.response.PaymentAllocationResponse;
import com.smartgrocery.dto.response.PaymentResponse;
import com.smartgrocery.entity.Payment;
import com.smartgrocery.entity.PaymentAllocation;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class PaymentMapper {

    public PaymentResponse toResponse(Payment payment, List<PaymentAllocation> allocations) {
        List<PaymentAllocationResponse> allocationResponses = allocations == null
                ? List.of()
                : allocations.stream().map(this::toAllocationResponse).toList();

        return new PaymentResponse(
                payment.getId(),
                payment.getPartyType(),
                payment.getDirection(),
                payment.getCustomer() != null ? payment.getCustomer().getId() : null,
                payment.getCustomer() != null ? payment.getCustomer().getName() : null,
                payment.getSupplier() != null ? payment.getSupplier().getId() : null,
                payment.getSupplier() != null ? payment.getSupplier().getName() : null,
                payment.getAmount(),
                payment.getPaymentMethod(),
                payment.getTransactionReference(),
                payment.getNotes(),
                payment.getPaymentDate(),
                payment.getRecordedBy().getId(),
                payment.getRecordedBy().getUsername(),
                allocationResponses
        );
    }

    private PaymentAllocationResponse toAllocationResponse(PaymentAllocation allocation) {
        return new PaymentAllocationResponse(
                allocation.getId(),
                allocation.getSale() != null ? allocation.getSale().getId() : null,
                allocation.getSale() != null ? allocation.getSale().getInvoiceNumber() : null,
                allocation.getPurchase() != null ? allocation.getPurchase().getId() : null,
                allocation.getPurchase() != null ? allocation.getPurchase().getPurchaseNumber() : null,
                allocation.getAllocatedAmount()
        );
    }
}
