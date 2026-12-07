package com.smartgrocery.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartgrocery.dto.request.RegisterUserRequest;
import com.smartgrocery.dto.response.UserResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.security.CustomUserDetailsService;
import com.smartgrocery.security.JwtTokenProvider;
import com.smartgrocery.security.RestAccessDeniedHandler;
import com.smartgrocery.security.RestAuthenticationEntryPoint;
import com.smartgrocery.security.SecurityConfig;
import com.smartgrocery.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class UserControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void listUsers_unauthenticatedReturns401Json() throws Exception {
        mockMvc.perform(get("/api/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void registerUser_staffRoleReturns403Forbidden() throws Exception {
        CustomUserDetails staffPrincipal = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);
        RegisterUserRequest request = new RegisterUserRequest(
                "New Staff", "newstaff", "new@smartgrocery.local", null, "Password123", RoleName.ROLE_STAFF
        );

        mockMvc.perform(post("/api/users")
                        .with(SecurityMockMvcRequestPostProcessors.user(staffPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void registerUser_adminWithInvalidEmailReturns400FieldErrors() throws Exception {
        CustomUserDetails adminPrincipal = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        RegisterUserRequest invalid = new RegisterUserRequest(
                "New Staff", "newstaff", "not-an-email", null, "short", RoleName.ROLE_STAFF
        );

        mockMvc.perform(post("/api/users")
                        .with(SecurityMockMvcRequestPostProcessors.user(adminPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void registerUser_adminValidRequestReturns201Created() throws Exception {
        CustomUserDetails adminPrincipal = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        RegisterUserRequest request = new RegisterUserRequest(
                "New Staff", "newstaff", "new@smartgrocery.local", "9876543210", "Password123", RoleName.ROLE_STAFF
        );

        UserResponse created = new UserResponse(
                10L, "New Staff", "newstaff", "new@smartgrocery.local", "9876543210", true,
                Set.of("ROLE_STAFF"), Instant.now()
        );
        when(userService.registerUser(any(), eq(1L))).thenReturn(created);

        mockMvc.perform(post("/api/users")
                        .with(SecurityMockMvcRequestPostProcessors.user(adminPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("newstaff"))
                .andExpect(jsonPath("$.roles[0]").value("ROLE_STAFF"));
    }

    private CustomUserDetails principalWithRole(Long id, String username, RoleName roleName) {
        User user = User.builder()
                .id(id)
                .fullName(username)
                .username(username)
                .email(username + "@smartgrocery.local")
                .passwordHash("encoded")
                .active(true)
                .roles(Set.of(Role.builder().id(1L).name(roleName).build()))
                .build();
        return new CustomUserDetails(user);
    }
}
