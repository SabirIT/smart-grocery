package com.smartgrocery.service;

import com.smartgrocery.dto.request.OcrVerifyRequest;
import com.smartgrocery.dto.response.OcrRecordResponse;
import com.smartgrocery.enums.OcrStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

public interface OcrService {

    OcrRecordResponse extractFromImage(MultipartFile file, Long actorUserId);

    OcrRecordResponse verifyAndSave(Long ocrId, OcrVerifyRequest request, Long actorUserId);

    OcrRecordResponse rejectRecord(Long ocrId, String reason, Long actorUserId);

    OcrRecordResponse getById(Long id);

    Page<OcrRecordResponse> listRecords(OcrStatus status, Pageable pageable);
}
