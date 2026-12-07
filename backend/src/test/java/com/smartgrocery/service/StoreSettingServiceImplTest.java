package com.smartgrocery.service;

import com.smartgrocery.dto.request.StoreSettingRequest;
import com.smartgrocery.dto.response.StoreSettingResponse;
import com.smartgrocery.entity.StoreSetting;
import com.smartgrocery.mapper.StoreSettingMapper;
import com.smartgrocery.repository.StoreSettingRepository;
import com.smartgrocery.service.impl.StoreSettingServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StoreSettingServiceImplTest {

    @Mock
    private StoreSettingRepository storeSettingRepository;
    @Mock
    private AuditLogService auditLogService;

    private StoreSettingServiceImpl storeSettingService;

    @BeforeEach
    void setUp() {
        storeSettingService = new StoreSettingServiceImpl(
                storeSettingRepository,
                new StoreSettingMapper(),
                auditLogService
        );
    }

    @Test
    void getSettings_createsDefaultRowWhenTableEmpty() {
        when(storeSettingRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.empty());
        when(storeSettingRepository.save(any(StoreSetting.class))).thenAnswer(inv -> {
            StoreSetting s = inv.getArgument(0);
            s.setId(1L);
            s.setUpdatedAt(Instant.now());
            return s;
        });

        StoreSettingResponse response = storeSettingService.getSettings();

        assertEquals(1L, response.id());
        assertEquals("Smart Grocery Store", response.storeName());
        assertEquals(30, response.nearExpiryDays());
        assertEquals(new BigDecimal("5.00"), response.defaultTaxPercent());
    }

    @Test
    void updateSettings_normalizesFieldsAndAudits() {
        StoreSetting existing = StoreSetting.builder()
                .id(1L)
                .storeName("Old Store")
                .nearExpiryDays(30)
                .defaultTaxPercent(new BigDecimal("5.00"))
                .build();

        StoreSettingRequest request = new StoreSettingRequest(
                "  FreshMart Grocery  ",
                "  MG Road  ",
                " 9876543210 ",
                " 29abcde1234f1z5 ",
                45,
                new BigDecimal("12.0")
        );

        when(storeSettingRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existing));
        when(storeSettingRepository.save(any(StoreSetting.class))).thenAnswer(inv -> {
            StoreSetting s = inv.getArgument(0);
            s.setUpdatedAt(Instant.now());
            return s;
        });

        StoreSettingResponse response = storeSettingService.updateSettings(request, 1L);

        assertEquals("FreshMart Grocery", response.storeName());
        assertEquals("29ABCDE1234F1Z5", response.gstin());
        assertEquals(45, response.nearExpiryDays());
        assertEquals(new BigDecimal("12.00"), response.defaultTaxPercent());
        verify(auditLogService).record(eq(1L), eq("STORE_SETTINGS_UPDATED"), eq("StoreSetting"), eq(1L), any());
    }
}
