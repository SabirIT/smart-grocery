package com.smartgrocery.controller;

import com.smartgrocery.dto.request.CustomerPaymentRequest;
import com.smartgrocery.dto.request.SupplierPaymentRequest;
import com.smartgrocery.dto.response.CustomerDueSummaryResponse;
import com.smartgrocery.dto.response.PaymentResponse;
import com.smartgrocery.dto.response.SupplierDueSummaryResponse;
import com.smartgrocery.enums.PartyType;
import com.smartgrocery.enums.PaymentDirection;
import com.smartgrocery.enums.PaymentMethod;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/customer")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<PaymentResponse> recordCustomerPayment(
            @Valid @RequestBody CustomerPaymentRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        PaymentResponse recorded = paymentService.recordCustomerPayment(request, principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(recorded);
    }

    @GetMapping("/customers/dues")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<List<CustomerDueSummaryResponse>> listCustomersWithDues() {
        return ResponseEntity.ok(paymentService.listCustomersWithDues());
    }

    @GetMapping("/customers/{customerId}/dues")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<CustomerDueSummaryResponse> getCustomerDueSummary(@PathVariable Long customerId) {
        return ResponseEntity.ok(paymentService.getCustomerDueSummary(customerId));
    }

    @GetMapping("/customers/{customerId}/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<List<PaymentResponse>> getCustomerPaymentHistory(@PathVariable Long customerId) {
        return ResponseEntity.ok(paymentService.getCustomerPaymentHistory(customerId));
    }

    @PostMapping("/supplier")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PaymentResponse> recordSupplierPayment(
            @Valid @RequestBody SupplierPaymentRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        PaymentResponse recorded = paymentService.recordSupplierPayment(request, principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(recorded);
    }

    @GetMapping("/suppliers/dues")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<SupplierDueSummaryResponse>> listSuppliersWithDues() {
        return ResponseEntity.ok(paymentService.listSuppliersWithDues());
    }

    @GetMapping("/suppliers/{supplierId}/dues")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SupplierDueSummaryResponse> getSupplierDueSummary(@PathVariable Long supplierId) {
        return ResponseEntity.ok(paymentService.getSupplierDueSummary(supplierId));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<PaymentResponse>> listPayments(
            @RequestParam(required = false) PartyType partyType,
            @RequestParam(required = false) PaymentDirection direction,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) PaymentMethod paymentMethod,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @PageableDefault(size = 20, sort = "paymentDate", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(paymentService.listPayments(
                partyType, direction, customerId, supplierId, paymentMethod, fromDate, toDate, pageable
        ));
    }
}
