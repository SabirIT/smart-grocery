package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.RegisterUserRequest;
import com.smartgrocery.dto.request.UpdateUserStatusRequest;
import com.smartgrocery.dto.response.UserResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.UserMapper;
import com.smartgrocery.repository.RoleRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public UserResponse registerUser(RegisterUserRequest request, Long actorUserId) {
        String normalizedUsername = request.username().trim().toLowerCase();
        String normalizedEmail = request.email().trim().toLowerCase();

        if (userRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            throw new DuplicateResourceException("Username '" + normalizedUsername + "' is already taken.");
        }
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("Email '" + normalizedEmail + "' is already registered.");
        }

        Role role = roleRepository.findByName(request.role())
                .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + request.role()));

        User user = User.builder()
                .fullName(request.fullName().trim())
                .username(normalizedUsername)
                .email(normalizedEmail)
                .phone(StringUtils.hasText(request.phone()) ? request.phone().trim() : null)
                .passwordHash(passwordEncoder.encode(request.password()))
                .active(true)
                .roles(Set.of(role))
                .build();

        User saved = userRepository.save(user);
        auditLogService.record(
                actorUserId,
                "USER_CREATED",
                "User",
                saved.getId(),
                "Registered user '" + saved.getUsername() + "' with role " + request.role()
        );

        return userMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UserResponse> listUsers(String search, Pageable pageable) {
        Page<User> users = StringUtils.hasText(search)
                ? userRepository.findByFullNameContainingIgnoreCaseOrUsernameContainingIgnoreCase(
                search.trim(), search.trim(), pageable)
                : userRepository.findAll(pageable);
        return users.map(userMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        return userMapper.toResponse(user);
    }

    @Override
    @Transactional
    public UserResponse updateUserStatus(Long targetUserId, UpdateUserStatusRequest request, Long actorUserId) {
        if (targetUserId.equals(actorUserId) && Boolean.FALSE.equals(request.active())) {
            throw new BusinessRuleException(
                    "SELF_DEACTIVATION_FORBIDDEN",
                    "Administrators cannot deactivate their own active account."
            );
        }

        User user = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + targetUserId));

        user.setActive(request.active());
        User saved = userRepository.save(user);

        auditLogService.record(
                actorUserId,
                request.active() ? "USER_ACTIVATED" : "USER_DEACTIVATED",
                "User",
                saved.getId(),
                "Updated active status to " + request.active() + " for '" + saved.getUsername() + "'"
        );

        return userMapper.toResponse(saved);
    }
}
