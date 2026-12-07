package com.smartgrocery.controller;

import com.smartgrocery.dto.request.ProductReturnRequest;
import com.smartgrocery.dto.response.ProductReturnResponse;
import com.smartgrocery.enums.ReturnStatus;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.service.ProductReturnService;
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

@RestController
@RequestMapping("/api/returns")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class ProductReturnController {

    private final ProductReturnService productReturnService;

    @PostMapping
    public ResponseEntity<ProductReturnResponse> processReturn(
            @Valid @RequestBody ProductReturnRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        ProductReturnResponse created = productReturnService.processReturn(request, principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<Page<ProductReturnResponse>> listReturns(
            @RequestParam(required = false) Long saleId,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) ReturnStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "returnDate", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(
                productReturnService.listReturns(saleId, customerId, status, fromDate, toDate, search, pageable)
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProductReturnResponse> getReturnById(@PathVariable Long id) {
        return ResponseEntity.ok(productReturnService.getReturnById(id));
    }
}
