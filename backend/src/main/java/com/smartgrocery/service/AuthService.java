package com.smartgrocery.service;

import com.smartgrocery.dto.request.LoginRequest;
import com.smartgrocery.dto.request.SetupAdminRequest;
import com.smartgrocery.dto.response.AuthResponse;
import com.smartgrocery.dto.response.SetupStatusResponse;
import com.smartgrocery.dto.response.UserResponse;

public interface AuthService {

    SetupStatusResponse getSetupStatus();

    AuthSessionResult setupInitialAdmin(SetupAdminRequest request);

    AuthSessionResult login(LoginRequest request);

    UserResponse getCurrentUser(Long userId);

    record AuthSessionResult(AuthResponse response, String jwtToken) {
    }
}
