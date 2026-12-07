package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.StoreSettingRequest;
import com.smartgrocery.dto.response.StoreSettingResponse;
import com.smartgrocery.entity.StoreSetting;
import com.smartgrocery.mapper.StoreSettingMapper;
import com.smartgrocery.repository.StoreSettingRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.StoreSettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
@RequiredArgsConstructor
public class StoreSettingServiceImpl implements StoreSettingService {

    private final StoreSettingRepository storeSettingRepository;
    private final StoreSettingMapper storeSettingMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public StoreSettingResponse getSettings() {
        return storeSettingMapper.toResponse(loadOrCreateDefault());
    }

    @Override
    @Transactional
    public StoreSettingResponse updateSettings(StoreSettingRequest request, Long actorUserId) {
        StoreSetting existing = loadOrCreateDefault();
        existing.setStoreName(request.storeName().trim());
        existing.setAddress(trimOrNull(request.address()));
        existing.setPhone(trimOrNull(request.phone()));
        existing.setGstin(trimUpperOrNull(request.gstin()));
        existing.setNearExpiryDays(request.nearExpiryDays());
        existing.setDefaultTaxPercent(request.defaultTaxPercent().setScale(2, RoundingMode.HALF_UP));

        StoreSetting saved = storeSettingRepository.save(existing);
        auditLogService.record(
                actorUserId,
                "STORE_SETTINGS_UPDATED",
                "StoreSetting",
                saved.getId(),
                "Updated store settings (nearExpiryDays=" + saved.getNearExpiryDays()
                        + ", defaultTaxPercent=" + saved.getDefaultTaxPercent() + ")"
        );
        return storeSettingMapper.toResponse(saved);
    }

    private StoreSetting loadOrCreateDefault() {
        return storeSettingRepository.findFirstByOrderByIdAsc()
                .orElseGet(() -> storeSettingRepository.save(StoreSetting.builder()
                        .storeName("Smart Grocery Store")
                        .nearExpiryDays(30)
                        .defaultTaxPercent(new BigDecimal("5.00"))
                        .build()));
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String trimUpperOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim().toUpperCase() : null;
    }
}
