package com.example.razorpay.payment.dto.response;

import com.example.razorpay.common.entity.Money;
import com.example.razorpay.common.enums.RefundStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record RefundResponse(
        UUID id,
        UUID paymentId,
        UUID merchantId,
        Money amount,
        RefundStatus status,
        LocalDateTime createdAt
) {
}
