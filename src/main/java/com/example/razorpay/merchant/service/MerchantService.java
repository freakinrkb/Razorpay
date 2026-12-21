package com.example.razorpay.merchant.service;

import com.example.razorpay.merchant.dto.request.ActivateMerchantRequest;
import com.example.razorpay.merchant.dto.response.MerchantResponse;

import java.util.UUID;

public interface MerchantService {

    MerchantResponse activate(UUID merchantId, ActivateMerchantRequest request);
}
