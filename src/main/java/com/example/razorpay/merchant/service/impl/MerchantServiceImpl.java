package com.example.razorpay.merchant.service.impl;

import com.example.razorpay.merchant.dto.request.ActivateMerchantRequest;
import com.example.razorpay.merchant.dto.response.MerchantResponse;
import com.example.razorpay.merchant.entity.Merchant;
import com.example.razorpay.merchant.mapper.MerchantMapper;
import com.example.razorpay.merchant.repository.MerchantRepository;
import com.example.razorpay.merchant.service.MerchantService;
import com.example.razorpay.common.exception.BusinessRuleViolationException;
import com.example.razorpay.common.exception.ResourceNotFoundException;
import com.example.razorpay.common.enums.MerchantStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MerchantServiceImpl implements MerchantService {

    private final MerchantRepository merchantRepository;
    private final MerchantMapper merchantMapper;

    @Override
    @Transactional
    public MerchantResponse activate(UUID merchantId, ActivateMerchantRequest request) {
        Merchant merchant = merchantRepository.findById(merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Merchant", merchantId));
        if (merchant.getStatus() == MerchantStatus.ACTIVE) {
            throw new BusinessRuleViolationException("MERCHANT_ALREADY_ACTIVE",
                    "Merchant is already ACTIVE: " + merchantId);
        }
        if (request != null) {
            if (request.settlementBankAccount() != null) merchant.setSettlementBankAccount(request.settlementBankAccount());
            if (request.settlementBankIfsc() != null) merchant.setSettlementBankIfsc(request.settlementBankIfsc());
            if (request.settlementBankAccountHolderName() != null) merchant.setSettlementBankAccountHolderName(request.settlementBankAccountHolderName());
        }
        merchant.setStatus(MerchantStatus.ACTIVE);
        merchant = merchantRepository.save(merchant);
        return merchantMapper.toResponse(merchant);
    }
}
