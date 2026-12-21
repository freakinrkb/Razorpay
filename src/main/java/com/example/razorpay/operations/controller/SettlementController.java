package com.example.razorpay.operations.controller;

import com.example.razorpay.operations.settlement.SettlementEngine;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

// Manual trigger for the nightly settlement batch (main runs via cron at 23:00).
// Secured by the JWT filter chain (/v1/admin/**) in the monolith.
@RestController
@RequestMapping("/v1/admin/settlements")
@RequiredArgsConstructor
public class SettlementController {

    private final SettlementEngine settlementEngine;

    @PostMapping("/run")
    public ResponseEntity<Map<String, String>> run() {
        settlementEngine.run();
        return ResponseEntity.ok(Map.of("status", "COMPLETED"));
    }
}
