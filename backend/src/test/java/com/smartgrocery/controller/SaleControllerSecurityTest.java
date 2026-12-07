package com.smartgrocery.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartgrocery.dto.request.SaleItemRequest;
import com.smartgrocery.dto.request.SaleRequest;
import com.smartgrocery.dto.response.SaleResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.PaymentMethod;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.enums.SaleStatus;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.security.CustomUserDetailsService;
import com.smartgrocery.security.JwtTokenProvider;
import com.smartgrocery.security.RestAccessDeniedHandler;
import com.smartgrocery.security.RestAuthenticationEntryPoint;
import com.smartgrocery.security.SecurityConfig;
import com.smartgrocery.service.SaleReceiptPdfService;
import com.smartgrocery.service.SaleService;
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
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SaleController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class SaleControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private SaleService saleService;

    @MockitoBean
    private SaleReceiptPdfService saleReceiptPdfService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void listSales_unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/api/sales"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void validationErrorsReturn400() throws Exception {
        CustomUserDetails staff = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);
        SaleRequest invalid = new SaleRequest("not-a-uuid", null, null, null, null, null, List.of());

        mockMvc.perform(post("/api/sales")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.idempotencyKey").exists())
                .andExpect(jsonPath("$.fieldErrors.items").exists());
    }

    @Test
    void staffCanCheckoutListLookupAndDownloadReceiptPdf() throws Exception {
        CustomUserDetails staff = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);
        String idem = UUID.randomUUID().toString();
        SaleRequest req = new SaleRequest(
                idem, null, BigDecimal.ZERO, new BigDecimal("105.00"), PaymentMethod.CASH, null,
                List.of(new SaleItemRequest(null, "8901234567890", null, null, 1, BigDecimal.ZERO))
        );
        SaleResponse resp = new SaleResponse(
                10L, "INV-20261204-ABCD1234", idem, null, "Walk-in Customer", null,
                2L, "staff1", new BigDecimal("105.00"), BigDecimal.ZERO, new BigDecimal("5.00"),
                new BigDecimal("105.00"), new BigDecimal("105.00"), BigDecimal.ZERO,
                SaleStatus.COMPLETED, Instant.now(), List.of()
        );

        when(saleService.createSale(any(), eq(2L))).thenReturn(resp);
        when(saleService.listSales(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(resp), PageRequest.of(0, 20), 1));
        when(saleService.getSaleById(10L)).thenReturn(resp);
        when(saleReceiptPdfService.generateInvoicePdf(resp)).thenReturn("%PDF-1.4 sample".getBytes());

        mockMvc.perform(post("/api/sales")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.invoiceNumber").value("INV-20261204-ABCD1234"));

        mockMvc.perform(get("/api/sales")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(10));

        mockMvc.perform(get("/api/sales/10/receipt")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));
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
