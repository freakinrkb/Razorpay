package com.example.razorpay.payment.dto.request;

import com.example.razorpay.common.entity.Money;
import java.util.Map;

// amount == null means full refund of the captured payment.
public record RefundRequest(
        Money amount,
        Map<String, Object> notes
) {
}
