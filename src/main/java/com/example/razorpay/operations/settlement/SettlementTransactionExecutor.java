package com.example.razorpay.operations.settlement;


import com.example.razorpay.common.dto.SettlementBankDetails;
import com.example.razorpay.common.entity.Money;
import com.example.razorpay.common.enums.EventAggregateType;
import com.example.razorpay.common.enums.SettlementStatus;
import com.example.razorpay.common.exception.ResourceNotFoundException;
import com.example.razorpay.merchant.api.MerchantLookupService;
import com.example.razorpay.operations.entity.Settlement;
import com.example.razorpay.operations.entity.SettlementPayment;
import com.example.razorpay.operations.entity.SettlementPaymentId;
import com.example.razorpay.operations.repository.SettlementPaymentRepository;
import com.example.razorpay.operations.repository.SettlementRepository;
import com.example.razorpay.operations.settlement.dto.BankTransferResult;
import com.example.razorpay.common.enums.PaymentEvent;
import com.example.razorpay.common.enums.PaymentStatus;
import com.example.razorpay.payment.repository.PaymentRepository;
import com.example.razorpay.payment.statemachine.PaymentTransitionService;
import com.example.razorpay.payment.api.PaymentLookupService;
import com.example.razorpay.payment.entity.Payment;
import com.example.razorpay.payment.outbox.OutboxEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class SettlementTransactionExecutor {

    private static final double FEE_RATE = 0.02;
    private static final double GST_RATE = 0.18;

    private final PaymentLookupService paymentLookupService;
    private final SettlementRepository settlementRepository;
    private final SettlementPaymentRepository settlementPaymentRepository;
    private final MerchantLookupService merchantLookupService;
    private final BankTransferProcessor bankTransferProcessor;
    // Todo: publisher inside it's own db
    private final OutboxEventPublisher outboxEventPublisher;
    private final PaymentRepository paymentRepository;
    private final PaymentTransitionService paymentTransitionService;

    @Transactional
    public void processForMerchant(UUID merchantId, LocalDate settlementDate) {
        List<Payment> unsettledPayments = paymentLookupService.findUnsettledCapturedPayments(merchantId);

        // Guard against double settlement: a payment already linked to a
        // non-FAILED settlement (e.g. still TRANSFER_PENDING) must not be
        // picked up again by a concurrent/second run.
        if (!unsettledPayments.isEmpty()) {
            var alreadyLinked = settlementPaymentRepository
                    .findByIdPaymentIdIn(unsettledPayments.stream().map(Payment::getId).toList())
                    .stream()
                    .filter(link -> link.getSettlement().getStatus() != SettlementStatus.FAILED)
                    .map(link -> link.getId().getPaymentId())
                    .collect(java.util.stream.Collectors.toSet());
            unsettledPayments = unsettledPayments.stream()
                    .filter(p -> !alreadyLinked.contains(p.getId()))
                    .toList();
        }
        if (unsettledPayments.isEmpty()) return;

        log.info("Processing {} unsettled payments for merchantId: {} on {} date",
                unsettledPayments.size(), merchantId, settlementDate);

        Money gross = unsettledPayments.stream()
                .map(Payment::getAmount)
                .reduce(Money::add)
                .orElseThrow();

        int fee = Math.toIntExact(Math.round(gross.getAmountUnits() * FEE_RATE));
        int gst = Math.toIntExact(Math.round(fee * GST_RATE));
        Money feeAmount = Money.of(fee, gross.getCurrency());
        Money gstAmount = Money.of(gst, gross.getCurrency());
        Money netAmount = gross.subtract(feeAmount).subtract(gstAmount);

        Settlement settlement = Settlement.builder()
                .merchantId(merchantId)
                .grossAmount(gross)
                .feeAmount(feeAmount)
                .gstAmount(gstAmount)
                .netAmount(netAmount)
                .status(SettlementStatus.INITIATED)
                .build();

        settlementRepository.save(settlement);

        try {
            List<SettlementPayment> links = new ArrayList<>();
            for (Payment p : unsettledPayments) {
                links.add(SettlementPayment.builder()
                        .id(new SettlementPaymentId(settlement.getId(), p.getId()))
                        .settlement(settlement)
                        .build());
            }
            settlementPaymentRepository.saveAll(links);

            SettlementBankDetails settlementBankDetails = merchantLookupService.getSettlementBankDetails(merchantId);
            BankTransferResult bankTransferResult = bankTransferProcessor.initiate(settlement.getId(), merchantId, netAmount,
                    settlementBankDetails.accountNumber(), settlementBankDetails.ifsc());

            settlement.setStatus(SettlementStatus.TRANSFER_PENDING);
            settlement.setBankReference(bankTransferResult.registrationRef());

            settlementRepository.save(settlement);
        } catch (Exception e) {
            log.error("Settlement failed for settlementId: {} on date: {}", settlement.getId(), settlementDate, e);
            settlement.setStatus(SettlementStatus.FAILED);
            settlementRepository.save(settlement);
        }
    }

    @Transactional
    public void resolveTransfer(UUID settlementId,
                                String errorCode, String errorDescription) {

        Settlement settlement = settlementRepository.findById(settlementId).orElseThrow(
                () -> new ResourceNotFoundException("Settlement", settlementId));

        if (settlement.getStatus() != SettlementStatus.TRANSFER_PENDING) {
            log.info("Settlement resolved, skipping for id: {}", settlement.getId());
            return;
        }

        if (errorCode == null) { // success
            settlement.setStatus(SettlementStatus.PROCESSED);
            settlement.setProcessedAt(LocalDateTime.now());
            settlementRepository.save(settlement);

            // Mark the settled payments CAPTURED -> SETTLED. Without this they keep
            // matching findUnsettledCapturedPayments() and would be settled (paid
            // out) again on the next run.
            for (SettlementPayment link : settlementPaymentRepository.findBySettlement_Id(settlementId)) {
                Payment settledPayment = paymentRepository.findByIdForUpdate(link.getId().getPaymentId())
                        .orElseThrow(() -> new ResourceNotFoundException("Payment", link.getId().getPaymentId()));
                if (settledPayment.getStatus() == PaymentStatus.CAPTURED) {
                    paymentTransitionService.apply(settledPayment, PaymentEvent.SETTLE);
                    settledPayment.setSettledAt(LocalDateTime.now());
                    paymentRepository.save(settledPayment);
                }
            }

            log.info("Settlement processed successfully, settlementId: {}", settlement.getId());

            outboxEventPublisher.publish(EventAggregateType.SETTLEMENT, settlementId,
                    "SETTLEMENT_PROCESSED", Map.of(
                            "settlementId", settlement.getId().toString(),
                            "merchantId", settlement.getMerchantId(),
                            "status", settlement.getStatus().name(),
                            "settlementAmount", settlement.getNetAmount().getAmountUnits(),
                            "settlementCurrency", settlement.getNetAmount().getCurrency()
                    ));
        } else { // failed
            settlement.setStatus(SettlementStatus.FAILED);
            settlement.setFailureReason(errorCode+" : "+errorDescription);
            settlementRepository.save(settlement);
            log.warn("Settlement failed, settlementId: {}", settlement.getId());
            outboxEventPublisher.publish(EventAggregateType.SETTLEMENT, settlementId,
                    "SETTLEMENT_FAILED", Map.of(
                            "settlementId", settlement.getId().toString(),
                            "merchantId", settlement.getMerchantId(),
                            "status", settlement.getStatus().name(),
                            "settlementAmount", settlement.getNetAmount().getAmountUnits(),
                            "settlementCurrency", settlement.getNetAmount().getCurrency()
                    ));
        }

    }



}




















