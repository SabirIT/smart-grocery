package com.smartgrocery.service;

import com.smartgrocery.dto.request.RegisterUserRequest;
import com.smartgrocery.dto.request.UpdateUserStatusRequest;
import com.smartgrocery.dto.response.UserResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface UserService {

    UserResponse registerUser(RegisterUserRequest request, Long actorUserId);

    Page<UserResponse> listUsers(String search, Pageable pageable);

    UserResponse getUserById(Long id);

    UserResponse updateUserStatus(Long targetUserId, UpdateUserStatusRequest request, Long actorUserId);
}
