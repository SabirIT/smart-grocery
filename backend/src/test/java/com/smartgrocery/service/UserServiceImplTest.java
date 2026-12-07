package com.smartgrocery.service;

import com.smartgrocery.dto.request.RegisterUserRequest;
import com.smartgrocery.dto.request.UpdateUserStatusRequest;
import com.smartgrocery.dto.response.UserResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.exception.DuplicateResourceException;
import com.smartgrocery.mapper.UserMapper;
import com.smartgrocery.repository.RoleRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuditLogService auditLogService;

    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        userService = new UserServiceImpl(
                userRepository,
                roleRepository,
                passwordEncoder,
                new UserMapper(),
                auditLogService
        );
    }

    @Test
    void registerUser_createsStaffAccountWithEncodedPasswordAndAuditLog() {
        RegisterUserRequest request = new RegisterUserRequest(
                "Asha Verma",
                "asha.staff",
                "asha@smartgrocery.local",
                "9876543210",
                "StrongPass123",
                RoleName.ROLE_STAFF
        );

        Role staffRole = Role.builder().id(2L).name(RoleName.ROLE_STAFF).build();
        when(userRepository.existsByUsernameIgnoreCase("asha.staff")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("asha@smartgrocery.local")).thenReturn(false);
        when(roleRepository.findByName(RoleName.ROLE_STAFF)).thenReturn(Optional.of(staffRole));
        when(passwordEncoder.encode("StrongPass123")).thenReturn("$2a$12$hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(10L);
            u.setCreatedAt(Instant.now());
            return u;
        });

        UserResponse response = userService.registerUser(request, 1L);

        assertEquals(10L, response.id());
        assertEquals("asha.staff", response.username());
        assertTrue(response.active());
        assertTrue(response.roles().contains("ROLE_STAFF"));
        verify(auditLogService).record(eq(1L), eq("USER_CREATED"), eq("User"), eq(10L), any());
    }

    @Test
    void registerUser_throwsDuplicateWhenUsernameExists() {
        RegisterUserRequest request = new RegisterUserRequest(
                "Asha Verma",
                "existing",
                "asha@smartgrocery.local",
                null,
                "StrongPass123",
                RoleName.ROLE_STAFF
        );
        when(userRepository.existsByUsernameIgnoreCase("existing")).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> userService.registerUser(request, 1L));
    }

    @Test
    void updateUserStatus_blocksAdminFromDeactivatingSelf() {
        assertThrows(
                BusinessRuleException.class,
                () -> userService.updateUserStatus(1L, new UpdateUserStatusRequest(false), 1L)
        );
    }

    @Test
    void updateUserStatus_deactivatesTargetUserAndAudits() {
        User staff = User.builder()
                .id(5L)
                .fullName("Staff One")
                .username("staff1")
                .email("staff1@smartgrocery.local")
                .passwordHash("$2a$12$hashed")
                .active(true)
                .roles(Set.of(Role.builder().id(2L).name(RoleName.ROLE_STAFF).build()))
                .build();

        when(userRepository.findById(5L)).thenReturn(Optional.of(staff));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse response = userService.updateUserStatus(5L, new UpdateUserStatusRequest(false), 1L);

        assertFalse(response.active());
        verify(auditLogService).record(eq(1L), eq("USER_DEACTIVATED"), eq("User"), eq(5L), any());
    }
}
