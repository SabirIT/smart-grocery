package com.smartgrocery.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartgrocery.dto.request.BatchStatusRequest;
import com.smartgrocery.dto.request.ProductBatchRequest;
import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.security.CustomUserDetailsService;
import com.smartgrocery.security.JwtTokenProvider;
import com.smartgrocery.security.RestAccessDeniedHandler;
import com.smartgrocery.security.RestAuthenticationEntryPoint;
import com.smartgrocery.security.SecurityConfig;
import com.smartgrocery.service.ProductBatchService;
import com.smartgrocery.service.QrCodeService;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProductBatchController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class ProductBatchControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ProductBatchService productBatchService;

    @MockitoBean
    private QrCodeService qrCodeService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void listBatches_unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/api/batches"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void staffCanCreateLookupQrAndFefoBatchesButCannotToggleStatus() throws Exception {
        CustomUserDetails staff = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);
        ProductBatchRequest request = new ProductBatchRequest(
                1L, "LOT-A1", LocalDate.now().minusDays(2), LocalDate.now().plusDays(45),
                new BigDecimal("60.00"), new BigDecimal("58.00"), new BigDecimal("48.00"), 30, null
        );
        ProductBatchResponse response = sampleBatchResponse(15L, true);

        when(productBatchService.createBatch(any(), eq(2L))).thenReturn(response);
        when(productBatchService.getBatchByQrToken("qr-token-15")).thenReturn(response);
        when(productBatchService.getEligibleFefoBatches(1L)).thenReturn(List.of(response));

        mockMvc.perform(post("/api/batches")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.qrToken").value("qr-token-15"));

        mockMvc.perform(get("/api/batches/qr/qr-token-15")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lotNumber").value("LOT-A1"));

        mockMvc.perform(get("/api/batches/product/1/fefo")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(15));

        mockMvc.perform(patch("/api/batches/15/status")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BatchStatusRequest(false))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void createBatch_invalidFieldsReturn400() throws Exception {
        CustomUserDetails admin = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        ProductBatchRequest invalid = new ProductBatchRequest(
                null, "", null, null, new BigDecimal("-1.00"), null, new BigDecimal("10.00"), 0, null
        );

        mockMvc.perform(post("/api/batches")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.productId").exists())
                .andExpect(jsonPath("$.fieldErrors.expiryDate").exists())
                .andExpect(jsonPath("$.fieldErrors.receivedQuantity").exists());
    }

    @Test
    void adminCanUpdateBatchStatus() throws Exception {
        CustomUserDetails admin = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        when(productBatchService.updateBatchStatus(15L, false, 1L)).thenReturn(sampleBatchResponse(15L, false));

        mockMvc.perform(patch("/api/batches/15/status")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BatchStatusRequest(false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void qrImageAndLabel_accessibleToStaffWhileRegenerateIsAdminOnly() throws Exception {
        CustomUserDetails staff = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);
        CustomUserDetails admin = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        ProductBatchResponse batch = sampleBatchResponse(15L, true);

        when(productBatchService.getBatchById(15L)).thenReturn(batch);
        when(qrCodeService.generateQrPng("qr-token-15", 250)).thenReturn(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47});
        when(qrCodeService.generateBatchLabelPdf(batch)).thenReturn("%PDF-1.4".getBytes());
        when(productBatchService.regenerateQrToken(15L, 1L)).thenReturn(batch);

        mockMvc.perform(get("/api/batches/15/qr-image")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));

        mockMvc.perform(get("/api/batches/15/qr-label")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        mockMvc.perform(post("/api/batches/15/qr-regenerate")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(post("/api/batches/15/qr-regenerate")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.qrToken").value("qr-token-15"));
    }

    private ProductBatchResponse sampleBatchResponse(Long id, boolean active) {
        return new ProductBatchResponse(
                id,
                1L,
                "Amul Gold Milk 1L",
                "Amul",
                "8901262010016",
                "LOT-A1",
                LocalDate.now().minusDays(2),
                LocalDate.now().plusDays(45),
                new BigDecimal("60.00"),
                new BigDecimal("58.00"),
                new BigDecimal("48.00"),
                30,
                30,
                0,
                0,
                0,
                "qr-token-15",
                active,
                false,
                false,
                Instant.now()
        );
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
