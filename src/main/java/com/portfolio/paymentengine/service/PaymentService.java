package com.portfolio.paymentengine.service;

import com.portfolio.paymentengine.domain.*;
import com.portfolio.paymentengine.dto.*;
import com.portfolio.paymentengine.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentAuditLogRepository auditLogRepository;

    @Transactional
    public PaymentResponse createPayment(String idempotencyKey, CreatePaymentRequest request) {
        Payment payment = Payment.builder()
                .idempotencyKey(idempotencyKey)
                .merchantId(request.merchantId())
                .amount(request.amount())
                .currency(request.currency().toUpperCase())
                .status(PaymentStatus.INITIATED)
                .build();

        Payment saved = paymentRepository.save(payment);

        auditLogRepository.save(PaymentAuditLog.builder()
                .paymentId(saved.getId())
                .previousStatus(null)
                .newStatus(PaymentStatus.INITIATED)
                .reason("Payment request initiated")
                .build());

        return PaymentResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(UUID id) {
        return paymentRepository.findById(id)
                .map(PaymentResponse::from)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found: " + id));
    }

    @Transactional(readOnly = true)
    public List<PaymentAuditLog> getAuditLogs(UUID id) {
        return auditLogRepository.findByPaymentIdOrderByCreatedAtAsc(id);
    }

    @Transactional
    public void processWebhookStatusUpdate(UUID paymentId, PaymentStatus newStatus, String providerRef, String reason) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found: " + paymentId));

        // Guard against duplicate webhook deliveries (idempotent state transition)
        if (payment.getStatus() == newStatus) {
            return;
        }

        PaymentStatus previousStatus = payment.getStatus();
        payment.setStatus(newStatus);
        if (providerRef != null) {
            payment.setProviderRef(providerRef);
        }
        paymentRepository.save(payment);

        auditLogRepository.save(PaymentAuditLog.builder()
                .paymentId(payment.getId())
                .previousStatus(previousStatus)
                .newStatus(newStatus)
                .reason(reason != null ? reason : "Updated via provider webhook")
                .build());
    }

}
