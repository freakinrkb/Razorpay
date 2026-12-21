package com.example.razorpay.merchant.controller;

import com.example.razorpay.merchant.dto.request.ActivateMerchantRequest;
import com.example.razorpay.merchant.dto.response.MerchantResponse;
import com.example.razorpay.merchant.service.MerchantService;
import com.example.razorpay.merchant.security.MerchantContext;
import com.example.razorpay.common.exception.BusinessRuleViolationException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Objects;
import java.util.UUID;

@RestController
@RequestMapping("/v1/merchants")
@RequiredArgsConstructor
public class MerchantController {

    private final MerchantService merchantService;
    private final MerchantContext merchantContext;

    // KYC activation: PENDING_KYC -> ACTIVE. Settlement only processes ACTIVE
    // merchants, so without this endpoint no API-created merchant could ever
    // be settled. A merchant may only activate itself in this demo.
    @PostMapping("/{merchantId}/activate")
    public ResponseEntity<MerchantResponse> activate(@PathVariable UUID merchantId,
                                                       @RequestBody(required = false) ActivateMerchantRequest request) {
        if (!Objects.equals(merchantContext.getMerchantId(), merchantId)) {
            throw new BusinessRuleViolationException("MERCHANT_ACTIVATION_FORBIDDEN",
                    "A merchant can only activate itself");
        }
        return ResponseEntity.ok(merchantService.activate(merchantId, request));
    }
}
