package com.smartgrocery.mapper;

import com.smartgrocery.dto.response.StoreSettingResponse;
import com.smartgrocery.entity.StoreSetting;
import org.springframework.stereotype.Component;

@Component
public class StoreSettingMapper {

    public StoreSettingResponse toResponse(StoreSetting setting) {
        return new StoreSettingResponse(
                setting.getId(),
                setting.getStoreName(),
                setting.getAddress(),
                setting.getPhone(),
                setting.getGstin(),
                setting.getNearExpiryDays(),
                setting.getDefaultTaxPercent(),
                setting.getUpdatedAt()
        );
    }
}
