package com.smartgrocery.service.impl;

import com.smartgrocery.dto.request.LoginRequest;
import com.smartgrocery.dto.request.SetupAdminRequest;
import com.smartgrocery.dto.response.AuthResponse;
import com.smartgrocery.dto.response.SetupStatusResponse;
import com.smartgrocery.dto.response.UserResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.ResourceNotFoundException;
import com.smartgrocery.mapper.UserMapper;
import com.smartgrocery.repository.RoleRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.security.JwtTokenProvider;
import com.smartgrocery.service.AuditLogService;
import com.smartgrocery.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final UserMapper userMapper;
    private final AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public SetupStatusResponse getSetupStatus() {
        return new SetupStatusResponse(userRepository.count() == 0);
    }

    @Override
    @Transactional
    public AuthSessionResult setupInitialAdmin(SetupAdminRequest request) {
        if (userRepository.count() > 0) {
            throw new BusinessRuleException(
                    "ADMIN_ALREADY_INITIALIZED",
                    "Initial owner setup is locked because an account already exists."
            );
        }

        Role adminRole = roleRepository.findByName(RoleName.ROLE_ADMIN)
                .orElseThrow(() -> new ResourceNotFoundException("Role ROLE_ADMIN not found. Ensure seed.sql ran."));

        User owner = User.builder()
                .fullName(request.fullName().trim())
                .username(request.username().trim().toLowerCase())
                .email(request.email().trim().toLowerCase())
                .phone(request.phone() != null && !request.phone().isBlank() ? request.phone().trim() : null)
                .passwordHash(passwordEncoder.encode(request.password()))
                .active(true)
                .roles(Set.of(adminRole))
                .build();

        User saved = userRepository.save(owner);
        auditLogService.record(saved.getId(), "ADMIN_INITIALIZED", "User", saved.getId(), "Initial owner account created");

        String token = jwtTokenProvider.generateToken(new CustomUserDetails(saved));
        return new AuthSessionResult(new AuthResponse(userMapper.toResponse(saved), "Owner account initialized."), token);
    }

    @Override
    @Transactional(readOnly = true)
    public AuthSessionResult login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username().trim(), request.password())
        );

        CustomUserDetails principal = (CustomUserDetails) authentication.getPrincipal();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user record not found."));

        String token = jwtTokenProvider.generateToken(principal);
        return new AuthSessionResult(new AuthResponse(userMapper.toResponse(user), "Login successful."), token);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        return userMapper.toResponse(user);
    }
}
