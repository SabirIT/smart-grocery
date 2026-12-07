package com.smartgrocery.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartgrocery.dto.request.StockAdjustmentRequest;
import com.smartgrocery.dto.response.StockMovementResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.enums.StockAdjustmentType;
import com.smartgrocery.enums.StockMovementType;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.security.CustomUserDetailsService;
import com.smartgrocery.security.JwtTokenProvider;
import com.smartgrocery.security.RestAccessDeniedHandler;
import com.smartgrocery.security.RestAuthenticationEntryPoint;
import com.smartgrocery.security.SecurityConfig;
import com.smartgrocery.service.InventoryService;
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
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InventoryController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class InventoryControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private InventoryService inventoryService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void alerts_unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/api/inventory/alerts/low-stock"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void staffCanReadAlertsAndMovementsButCannotAdjustStock() throws Exception {
        CustomUserDetails staff = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);

        when(inventoryService.getLowStockAlerts()).thenReturn(List.of());
        when(inventoryService.listMovements(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        mockMvc.perform(get("/api/inventory/alerts/low-stock")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/inventory/movements")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isOk());

        StockAdjustmentRequest req = new StockAdjustmentRequest(
                10L, StockAdjustmentType.DAMAGE, 2, "Broken jar on shelf"
        );
        mockMvc.perform(post("/api/inventory/adjustments")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void adminAdjustmentValidationErrorReturns400() throws Exception {
        CustomUserDetails admin = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        StockAdjustmentRequest invalid = new StockAdjustmentRequest(null, null, 0, "");

        mockMvc.perform(post("/api/inventory/adjustments")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.batchId").exists())
                .andExpect(jsonPath("$.fieldErrors.adjustmentType").exists())
                .andExpect(jsonPath("$.fieldErrors.quantity").exists())
                .andExpect(jsonPath("$.fieldErrors.remarks").exists());
    }

    @Test
    void adminCanAdjustStock() throws Exception {
        CustomUserDetails admin = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        StockAdjustmentRequest req = new StockAdjustmentRequest(
                10L, StockAdjustmentType.DAMAGE, 2, "Damaged pack during handling"
        );
        StockMovementResponse resp = new StockMovementResponse(
                55L, 10L, 5L, "Butter 100g", "8901111111111", "LOT-1",
                StockMovementType.DAMAGE, -2, 8, "MANUAL_DAMAGE", 10L,
                "Damaged pack during handling", 1L, "owner", Instant.now()
        );

        when(inventoryService.adjustStock(any(), eq(1L))).thenReturn(resp);

        mockMvc.perform(post("/api/inventory/adjustments")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(55))
                .andExpect(jsonPath("$.movementType").value("DAMAGE"))
                .andExpect(jsonPath("$.quantityDelta").value(-2));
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
