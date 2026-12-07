package com.smartgrocery.controller;

import com.smartgrocery.dto.request.BatchStatusRequest;
import com.smartgrocery.dto.request.ProductBatchRequest;
import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.service.ProductBatchService;
import com.smartgrocery.service.QrCodeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/batches")
@RequiredArgsConstructor
public class ProductBatchController {

    private final ProductBatchService productBatchService;
    private final QrCodeService qrCodeService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ProductBatchResponse> createBatch(
            @Valid @RequestBody ProductBatchRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        ProductBatchResponse created = productBatchService.createBatch(request, principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<Page<ProductBatchResponse>> listBatches(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Integer expiringDays,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 20, sort = "expiryDate", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        return ResponseEntity.ok(productBatchService.listBatches(productId, expiringDays, active, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ProductBatchResponse> getBatchById(@PathVariable Long id) {
        return ResponseEntity.ok(productBatchService.getBatchById(id));
    }

    @GetMapping("/qr/{qrToken}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<ProductBatchResponse> getBatchByQrToken(@PathVariable String qrToken) {
        return ResponseEntity.ok(productBatchService.getBatchByQrToken(qrToken));
    }

    @GetMapping("/product/{productId}/fefo")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<List<ProductBatchResponse>> getEligibleFefoBatches(@PathVariable Long productId) {
        return ResponseEntity.ok(productBatchService.getEligibleFefoBatches(productId));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductBatchResponse> updateBatchStatus(
            @PathVariable Long id,
            @Valid @RequestBody BatchStatusRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(productBatchService.updateBatchStatus(id, request.active(), principal.getId()));
    }

    @GetMapping(value = "/{id}/qr-image", produces = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<byte[]> getBatchQrImage(
            @PathVariable Long id,
            @RequestParam(defaultValue = "250") int size
    ) {
        ProductBatchResponse batch = productBatchService.getBatchById(id);
        byte[] png = qrCodeService.generateQrPng(batch.qrToken(), size);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noStore())
                .body(png);
    }

    @GetMapping(value = "/{id}/qr-label", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public ResponseEntity<byte[]> getBatchQrLabelPdf(@PathVariable Long id) {
        ProductBatchResponse batch = productBatchService.getBatchById(id);
        byte[] pdf = qrCodeService.generateBatchLabelPdf(batch);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(
                ContentDisposition.inline().filename("batch-" + id + "-qr-label.pdf").build()
        );
        return new ResponseEntity<>(pdf, headers, HttpStatus.OK);
    }

    @PostMapping("/{id}/qr-regenerate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductBatchResponse> regenerateBatchQr(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(productBatchService.regenerateQrToken(id, principal.getId()));
    }
}
