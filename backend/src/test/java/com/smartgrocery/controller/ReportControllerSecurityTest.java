package com.smartgrocery.controller;

import com.smartgrocery.dto.response.ReportTypeInfoResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.ReportType;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.security.CustomUserDetailsService;
import com.smartgrocery.security.JwtTokenProvider;
import com.smartgrocery.security.RestAccessDeniedHandler;
import com.smartgrocery.security.RestAuthenticationEntryPoint;
import com.smartgrocery.security.SecurityConfig;
import com.smartgrocery.service.ReportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReportController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class ReportControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReportService reportService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void reportTypes_unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/api/reports/types"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void staffIsForbiddenFromReports() throws Exception {
        CustomUserDetails staff = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);
        mockMvc.perform(get("/api/reports/types")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(get("/api/reports/SALES_SUMMARY/pdf")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void adminCanListTypesAndDownloadPdfReport() throws Exception {
        CustomUserDetails admin = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        when(reportService.listAvailableReportTypes()).thenReturn(List.of(
                new ReportTypeInfoResponse(ReportType.SALES_SUMMARY, "Sales Summary", "Sales invoices", true, false)
        ));
        when(reportService.generatePdfReport(eq(ReportType.SALES_SUMMARY), any(), any(), any()))
                .thenReturn("%PDF-1.4\n...".getBytes(StandardCharsets.US_ASCII));

        mockMvc.perform(get("/api/reports/types")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("SALES_SUMMARY"));

        mockMvc.perform(get("/api/reports/SALES_SUMMARY/pdf")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"sales_summary.pdf\""));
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
