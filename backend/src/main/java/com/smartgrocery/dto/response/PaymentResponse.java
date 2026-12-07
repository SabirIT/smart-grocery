package com.smartgrocery.dto.response;

import com.smartgrocery.enums.PartyType;
import com.smartgrocery.enums.PaymentDirection;
import com.smartgrocery.enums.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PaymentResponse(
        Long id,
        PartyType partyType,
        PaymentDirection direction,
        Long customerId,
        String customerName,
        Long supplierId,
        String supplierName,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        String transactionReference,
        String notes,
        Instant paymentDate,
        Long recordedById,
        String recordedByUsername,
        List<PaymentAllocationResponse> allocations
) {
}
