package com.example.razorpay.operations.repository;


import com.example.razorpay.operations.entity.SettlementPayment;
import com.example.razorpay.operations.entity.SettlementPaymentId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SettlementPaymentRepository extends JpaRepository<SettlementPayment, SettlementPaymentId> {

    java.util.List<SettlementPayment> findBySettlement_Id(java.util.UUID settlementId);
    java.util.List<SettlementPayment> findByIdPaymentIdIn(java.util.Collection<java.util.UUID> paymentIds);
}
