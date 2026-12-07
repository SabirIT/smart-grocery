package com.smartgrocery.controller;

import com.smartgrocery.dto.response.DashboardSummaryResponse;
import com.smartgrocery.dto.response.ProfitReportResponse;
import com.smartgrocery.entity.Role;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.RoleName;
import com.smartgrocery.security.CustomUserDetails;
import com.smartgrocery.security.CustomUserDetailsService;
import com.smartgrocery.security.JwtTokenProvider;
import com.smartgrocery.security.RestAccessDeniedHandler;
import com.smartgrocery.security.RestAuthenticationEntryPoint;
import com.smartgrocery.security.SecurityConfig;
import com.smartgrocery.service.DashboardService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class DashboardControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DashboardService dashboardService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void summary_unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/api/dashboard/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void staffCanReadSummaryWithMaskedFinancialsButBlockedFromProfitEndpoint() throws Exception {
        CustomUserDetails staff = principalWithRole(2L, "staff1", RoleName.ROLE_STAFF);
        DashboardSummaryResponse resp = new DashboardSummaryResponse(
                LocalDate.now().minusDays(29), LocalDate.now(), 5L,
                new BigDecimal("1500.00"), new BigDecimal("75.00"), BigDecimal.ZERO, new BigDecimal("1500.00"),
                null, null, 2L, 1L, 0L, new BigDecimal("200.00"), null, List.of()
        );
        when(dashboardService.getSummary(any(), any(), eq(false))).thenReturn(resp);

        mockMvc.perform(get("/api/dashboard/summary")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSalesCount").value(5))
                .andExpect(jsonPath("$.grossProfit").doesNotExist());

        mockMvc.perform(get("/api/dashboard/profit")
                        .with(SecurityMockMvcRequestPostProcessors.user(staff)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void adminCanReadProfitReportAndFullSummary() throws Exception {
        CustomUserDetails admin = principalWithRole(1L, "owner", RoleName.ROLE_ADMIN);
        ProfitReportResponse profit = new ProfitReportResponse(
                LocalDate.now().minusDays(6), LocalDate.now(), 4L,
                new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("50.00"), BigDecimal.ZERO,
                new BigDecimal("1000.00"), new BigDecimal("700.00"), new BigDecimal("300.00"), List.of()
        );
        when(dashboardService.getProfitReport(any(), any())).thenReturn(profit);

        mockMvc.perform(get("/api/dashboard/profit")
                        .with(SecurityMockMvcRequestPostProcessors.user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grossProfit").value(300.00));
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
