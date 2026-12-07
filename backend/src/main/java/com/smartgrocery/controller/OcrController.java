package com.smartgrocery.controller;

import com.smartgrocery.dto.request.OcrVerifyRequest;
import com.smartgrocery.dto.response.OcrRecordResponse;
import com.smartgrocery.enums.OcrStatus;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.service.OcrService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/ocr")
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
@RequiredArgsConstructor
public class OcrController {

    private final OcrService ocrService;

    @PostMapping(value = "/extract", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<OcrRecordResponse> extractFromImage(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ocrService.extractFromImage(file, principal.getId()));
    }

    @PostMapping("/{id}/verify")
    public ResponseEntity<OcrRecordResponse> verifyAndSave(
            @PathVariable Long id,
            @Valid @RequestBody OcrVerifyRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ocrService.verifyAndSave(id, request, principal.getId()));
    }

    @PatchMapping("/{id}/reject")
    public ResponseEntity<OcrRecordResponse> rejectRecord(
            @PathVariable Long id,
            @RequestParam(required = false) String reason,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ocrService.rejectRecord(id, reason, principal.getId()));
    }

    @GetMapping
    public ResponseEntity<Page<OcrRecordResponse>> listRecords(
            @RequestParam(required = false) OcrStatus status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(ocrService.listRecords(status, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<OcrRecordResponse> getRecordById(@PathVariable Long id) {
        return ResponseEntity.ok(ocrService.getById(id));
    }
}
