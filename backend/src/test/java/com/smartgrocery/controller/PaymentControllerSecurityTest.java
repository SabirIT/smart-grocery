package com.smartgrocery.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartgrocery.dto.request.CustomerPaymentRequest;
import com.smartgrocery.dto.request.SupplierPaymentRequest;
import com.smartgrocery.dto.response.PaymentResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.PartyType;
import com.smartgrocery.enums.PaymentDirection;
import com.smartgrocery.enums.PaymentMethod;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.security.CustomUserDetailsService;
import com.smartgrocery.security.JwtTokenProvider;
import com.smartgrocery.security.RestAccessDeniedHandler;
import com.smartgrocery.security.RestAuthenticationEntryPoint;
import com.smartgrocery.security.SecurityConfig;
import com.smartgrocery.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class PaymentControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void listCustomerDues_unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/api/payments/customers/dues"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void staffCanRecordCustomerPaymentButBlockedFromSupplierAndAllPayments() throws Exception {
        CustomUserDetails staff = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);
        CustomerPaymentRequest req = new CustomerPaymentRequest(
                10L, new BigDecimal("100.00"), PaymentMethod.CASH, null, null, null
        );
        PaymentResponse resp = new PaymentResponse(
                1L, PartyType.CUSTOMER, PaymentDirection.INBOUND, 10L, "Aarav", null, null,
                new BigDecimal("100.00"), PaymentMethod.CASH, null, null, Instant.now(), 2L, "staff1", List.of()
        );
        when(paymentService.recordCustomerPayment(any(), eq(2L))).thenReturn(resp);

        mockMvc.perform(post("/api/payments/customer")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.partyType").value("CUSTOMER"));

        mockMvc.perform(get("/api/payments/suppliers/dues")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(get("/api/payments")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void adminCanRecordSupplierPaymentAndValidationRejectsZeroAmount() throws Exception {
        CustomUserDetails admin = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        SupplierPaymentRequest invalid = new SupplierPaymentRequest(
                20L, BigDecimal.ZERO, PaymentMethod.BANK_TRANSFER, null, null, null
        );

        mockMvc.perform(post("/api/payments/supplier")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.amount").exists());

        SupplierPaymentRequest valid = new SupplierPaymentRequest(
                20L, new BigDecimal("500.00"), PaymentMethod.BANK_TRANSFER, "NEFT-1", null, null
        );
        PaymentResponse resp = new PaymentResponse(
                2L, PartyType.SUPPLIER, PaymentDirection.OUTBOUND, null, null, 20L, "Metro",
                new BigDecimal("500.00"), PaymentMethod.BANK_TRANSFER, "NEFT-1", null, Instant.now(), 1L, "owner", List.of()
        );
        when(paymentService.recordSupplierPayment(any(), eq(1L))).thenReturn(resp);

        mockMvc.perform(post("/api/payments/supplier")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.direction").value("OUTBOUND"));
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
