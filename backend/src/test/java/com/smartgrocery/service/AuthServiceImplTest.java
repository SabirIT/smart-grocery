package com.smartgrocery.service;

import com.smartgrocery.dto.request.SetupAdminRequest;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.mapper.UserMapper;
import com.smartgrocery.repository.RoleRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.security.JwtTokenProvider;
import com.smartgrocery.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private AuditLogService auditLogService;

    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        authService = new AuthServiceImpl(
                userRepository,
                roleRepository,
                passwordEncoder,
                authenticationManager,
                jwtTokenProvider,
                new UserMapper(),
                auditLogService
        );
    }

    @Test
    void setupInitialAdmin_succeedsWhenNoUsersExist() {
        SetupAdminRequest request = new SetupAdminRequest(
                "Store Owner",
                "owner",
                "owner@smartgrocery.local",
                "9999988888",
                "OwnerPass123!"
        );
        Role adminRole = Role.builder().id(1L).name(RoleName.ROLE_ADMIN).build();

        when(userRepository.count()).thenReturn(0L);
        when(roleRepository.findByName(RoleName.ROLE_ADMIN)).thenReturn(Optional.of(adminRole));
        when(passwordEncoder.encode("OwnerPass123!")).thenReturn("$2a$12$hash");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(1L);
            u.setCreatedAt(Instant.now());
            return u;
        });
        when(jwtTokenProvider.generateToken(any())).thenReturn("jwt-token-value");

        AuthService.AuthSessionResult result = authService.setupInitialAdmin(request);

        assertEquals("owner", result.response().user().username());
        assertTrue(result.response().user().roles().contains("ROLE_ADMIN"));
        assertEquals("jwt-token-value", result.jwtToken());
    }

    @Test
    void setupInitialAdmin_throwsWhenUsersAlreadyExist() {
        SetupAdminRequest request = new SetupAdminRequest(
                "Store Owner",
                "owner",
                "owner@smartgrocery.local",
                null,
                "OwnerPass123!"
        );
        when(userRepository.count()).thenReturn(1L);

        assertThrows(BusinessRuleException.class, () -> authService.setupInitialAdmin(request));
    }
}
