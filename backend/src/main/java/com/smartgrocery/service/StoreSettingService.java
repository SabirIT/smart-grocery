package com.smartgrocery.service;

import com.smartgrocery.dto.request.StoreSettingRequest;
import com.smartgrocery.dto.response.StoreSettingResponse;

public interface StoreSettingService {

    StoreSettingResponse getSettings();

    StoreSettingResponse updateSettings(StoreSettingRequest request, Long actorUserId);
}
