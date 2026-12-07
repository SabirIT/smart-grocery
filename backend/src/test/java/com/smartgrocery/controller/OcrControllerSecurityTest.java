package com.smartgrocery.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartgrocery.dto.request.OcrVerifyRequest;
import com.smartgrocery.dto.response.OcrRecordResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.OcrStatus;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.security.CustomUserDetailsService;
import com.smartgrocery.security.JwtTokenProvider;
import com.smartgrocery.security.RestAccessDeniedHandler;
import com.smartgrocery.security.RestAuthenticationEntryPoint;
import com.smartgrocery.security.SecurityConfig;
import com.smartgrocery.service.OcrService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OcrController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class OcrControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private OcrService ocrService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void extractFromImage_unauthenticatedReturns401() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "label.jpg", "image/jpeg", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/api/ocr/extract").file(file))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void extractFromImage_staffRoleSucceeds() throws Exception {
        CustomUserDetails staff = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);
        MockMultipartFile file = new MockMultipartFile("file", "label.jpg", "image/jpeg", new byte[]{1, 2, 3});

        OcrRecordResponse response = new OcrRecordResponse(
                10L, "staff1", "ocr/uuid.jpg", "label.jpg", "image/jpeg", 3L,
                "MRP 50", "Milk", "Amul", null, LocalDate.now().plusDays(30),
                new BigDecimal("50.00"), "LOT1", "8901262010016", new BigDecimal("85.00"),
                OcrStatus.PENDING, null, null, null, Instant.now(), null
        );
        when(ocrService.extractFromImage(any(), eq(2L))).thenReturn(response);

        mockMvc.perform(multipart("/api/ocr/extract").file(file)
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.extractedMrp").value(50.00));
    }

    @Test
    void verifyAndSave_invalidPayloadReturns400() throws Exception {
        CustomUserDetails staff = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);
        OcrVerifyRequest invalid = new OcrVerifyRequest(
                1L, null, null, null, null, null, null, null, null,
                "", null, null, null, null, null, 0, null
        );

        mockMvc.perform(post("/api/ocr/10/verify")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.lotNumber").exists())
                .andExpect(jsonPath("$.fieldErrors.expiryDate").exists())
                .andExpect(jsonPath("$.fieldErrors.receivedQuantity").exists());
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
