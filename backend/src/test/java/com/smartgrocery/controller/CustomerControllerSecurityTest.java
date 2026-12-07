package com.smartgrocery.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartgrocery.dto.request.CustomerRequest;
import com.smartgrocery.dto.response.CustomerResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.security.CustomUserDetailsService;
import com.smartgrocery.security.JwtTokenProvider;
import com.smartgrocery.security.RestAccessDeniedHandler;
import com.smartgrocery.security.RestAuthenticationEntryPoint;
import com.smartgrocery.security.SecurityConfig;
import com.smartgrocery.service.CustomerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CustomerController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class CustomerControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CustomerService customerService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void listCustomers_unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/api/customers"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void staffCanCreateListAndLookupButCannotDeactivate() throws Exception {
        CustomUserDetails staff = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);
        CustomerRequest request = new CustomerRequest("Aarav Mehta", "9876543210", "Main Street", null);
        CustomerResponse resp = new CustomerResponse(
                10L, "Aarav Mehta", "9876543210", "Main Street", LocalDate.now(), true, Instant.now(), Instant.now()
        );

        when(customerService.createCustomer(any(), eq(2L))).thenReturn(resp);
        when(customerService.listCustomers(any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(resp), PageRequest.of(0, 20), 1));
        when(customerService.getCustomerByPhone("9876543210")).thenReturn(resp);

        mockMvc.perform(post("/api/customers")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10));

        mockMvc.perform(get("/api/customers")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].phone").value("9876543210"));

        mockMvc.perform(get("/api/customers/phone/9876543210")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Aarav Mehta"));

        mockMvc.perform(delete("/api/customers/10")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void adminCanDeactivateCustomerAndInvalidRequestReturns400() throws Exception {
        CustomUserDetails admin = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        CustomerResponse deactivated = new CustomerResponse(
                10L, "Aarav Mehta", "9876543210", "Main Street", LocalDate.now(), false, Instant.now(), Instant.now()
        );
        when(customerService.updateCustomerStatus(10L, false, 1L)).thenReturn(deactivated);

        mockMvc.perform(delete("/api/customers/10")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        CustomerRequest invalid = new CustomerRequest("", "12", null, null);
        mockMvc.perform(post("/api/customers")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.phone").exists());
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
