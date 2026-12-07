package com.smartgrocery.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartgrocery.dto.request.PurchaseItemRequest;
import com.smartgrocery.dto.request.PurchaseRequest;
import com.smartgrocery.dto.response.PurchaseItemResponse;
import com.smartgrocery.dto.response.PurchaseResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.PurchaseStatus;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.security.CustomUserDetailsService;
import com.smartgrocery.security.JwtTokenProvider;
import com.smartgrocery.security.RestAccessDeniedHandler;
import com.smartgrocery.security.RestAuthenticationEntryPoint;
import com.smartgrocery.security.SecurityConfig;
import com.smartgrocery.service.PurchaseService;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PurchaseController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class PurchaseControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private PurchaseService purchaseService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void listPurchases_unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/api/purchases"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void staffRoleIsBlockedFromPurchaseEndpoints() throws Exception {
        CustomUserDetails staff = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);

        mockMvc.perform(get("/api/purchases")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(post("/api/purchases/1/confirm")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void adminValidationErrorsReturn400() throws Exception {
        CustomUserDetails admin = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        PurchaseRequest invalid = new PurchaseRequest(null, null, null, null, true, List.of());

        mockMvc.perform(post("/api/purchases")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.supplierId").exists())
                .andExpect(jsonPath("$.fieldErrors.purchaseDate").exists())
                .andExpect(jsonPath("$.fieldErrors.items").exists());
    }

    @Test
    void adminCanCreateListGetConfirmAndCancelPurchase() throws Exception {
        CustomUserDetails admin = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        PurchaseItemRequest itemReq = new PurchaseItemRequest(
                null,
                5L,
                "LOT-100",
                null,
                LocalDate.now().plusMonths(6),
                new BigDecimal("120.00"),
                new BigDecimal("115.00"),
                10,
                new BigDecimal("95.00")
        );
        PurchaseRequest request = new PurchaseRequest(
                1L,
                "SUP-INV-1",
                LocalDate.now(),
                "Restock",
                false,
                List.of(itemReq)
        );

        PurchaseItemResponse itemResp = new PurchaseItemResponse(
                1L, 12L, 5L, "Green Tea", "8901234567890", "LOT-100",
                LocalDate.now().plusMonths(6), new BigDecimal("120.00"),
                new BigDecimal("115.00"), 10, new BigDecimal("95.00"), new BigDecimal("950.00")
        );
        PurchaseResponse draftResp = new PurchaseResponse(
                100L, "PUR-20261203-ABCD1234", 1L, "Metro Wholesale", "SUP-INV-1",
                LocalDate.now(), new BigDecimal("950.00"), PurchaseStatus.DRAFT,
                "Restock", 1L, "owner", Instant.now(), List.of(itemResp)
        );
        PurchaseResponse confirmedResp = new PurchaseResponse(
                100L, "PUR-20261203-ABCD1234", 1L, "Metro Wholesale", "SUP-INV-1",
                LocalDate.now(), new BigDecimal("950.00"), PurchaseStatus.CONFIRMED,
                "Restock", 1L, "owner", Instant.now(), List.of(itemResp)
        );
        PurchaseResponse cancelledResp = new PurchaseResponse(
                100L, "PUR-20261203-ABCD1234", 1L, "Metro Wholesale", "SUP-INV-1",
                LocalDate.now(), new BigDecimal("950.00"), PurchaseStatus.CANCELLED,
                "Restock", 1L, "owner", Instant.now(), List.of(itemResp)
        );

        when(purchaseService.createPurchase(any(), eq(1L))).thenReturn(draftResp);
        when(purchaseService.listPurchases(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(draftResp), PageRequest.of(0, 20), 1));
        when(purchaseService.getPurchaseById(100L)).thenReturn(draftResp);
        when(purchaseService.confirmPurchase(100L, 1L)).thenReturn(confirmedResp);
        when(purchaseService.cancelPurchase(100L, 1L)).thenReturn(cancelledResp);

        mockMvc.perform(post("/api/purchases")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.status").value("DRAFT"));

        mockMvc.perform(get("/api/purchases")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].purchaseNumber").value("PUR-20261203-ABCD1234"));

        mockMvc.perform(get("/api/purchases/100")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(950.0));

        mockMvc.perform(post("/api/purchases/100/confirm")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mockMvc.perform(post("/api/purchases/100/cancel")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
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
