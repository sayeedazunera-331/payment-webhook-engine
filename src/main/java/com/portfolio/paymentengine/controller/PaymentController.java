package com.portfolio.paymentengine.controller;

import com.portfolio.paymentengine.domain.PaymentAuditLog;
import com.portfolio.paymentengine.dto.*;
import com.portfolio.paymentengine.exception.DuplicateRequestException;
import com.portfolio.paymentengine.service.IdempotencyService;
import com.portfolio.paymentengine.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final IdempotencyService idempotencyService;

    @PostMapping
    public ResponseEntity<PaymentResponse> createPayment(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody CreatePaymentRequest request) {

        // 1. Try to acquire atomic lock in Redis
        if (!idempotencyService.tryAcquireLock(idempotencyKey)) {
            // 2. If key exists, check if a completed response is already cached
            Optional<PaymentResponse> cached = idempotencyService.getCachedResponse(idempotencyKey);
            if (cached.isPresent()) {
                return ResponseEntity.ok()
                        .header("X-Idempotency-Replay", "true")
                        .body(cached.get());
            }
            // 3. Otherwise, another thread is still processing this exact key right now
            throw new DuplicateRequestException("Request with Idempotency-Key is currently in progress: " + idempotencyKey);
        }

        try {
            // 4. Process payment in SQL Server
            PaymentResponse response = paymentService.createPayment(idempotencyKey, request);
            // 5. Cache the final response in Redis for 24 hours
            idempotencyService.saveResponse(idempotencyKey, response);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (Exception ex) {
            // 6. Release lock on failure so the client can retry later
            idempotencyService.releaseLock(idempotencyKey);
            throw ex;
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<PaymentResponse> getPayment(@PathVariable UUID id) {
        return ResponseEntity.ok(paymentService.getPayment(id));
    }

    @GetMapping("/{id}/audit")
    public ResponseEntity<List<PaymentAuditLog>> getAuditHistory(@PathVariable UUID id) {
        return ResponseEntity.ok(paymentService.getAuditLogs(id));
    }
}
