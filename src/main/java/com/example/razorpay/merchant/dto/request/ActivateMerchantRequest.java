package com.example.razorpay.merchant.dto.request;

// Settlement bank details supplied at KYC activation time (all optional in the
// demo simulator - the bank transfer processor ignores them - but stored on
// the merchant so SettlementTransactionExecutor can read them back).
public record ActivateMerchantRequest(
        String settlementBankAccount,
        String settlementBankIfsc,
        String settlementBankAccountHolderName
) {
}
