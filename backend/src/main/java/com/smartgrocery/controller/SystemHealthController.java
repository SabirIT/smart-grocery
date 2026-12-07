package com.smartgrocery.controller;

import com.smartgrocery.dto.response.SystemHealthResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/system")
@RequiredArgsConstructor
public class SystemHealthController {

    private final JdbcTemplate jdbcTemplate;

    @GetMapping("/health")
    public ResponseEntity<SystemHealthResponse> checkHealth() {
        Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
        String dbStatus = (result != null && result == 1) ? "CONNECTED" : "UNAVAILABLE";

        return ResponseEntity.ok(new SystemHealthResponse(
                "Smart Grocery API",
                "UP",
                dbStatus,
                Instant.now()
        ));
    }
}
