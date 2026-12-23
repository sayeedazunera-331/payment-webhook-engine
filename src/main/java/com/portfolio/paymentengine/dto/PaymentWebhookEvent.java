package com.portfolio.paymentengine.dto;

import com.portfolio.paymentengine.domain.PaymentStatus;
import java.util.UUID;

public record PaymentWebhookEvent(
        String eventId,
        UUID paymentId,
        PaymentStatus newStatus,
        String providerRef,
        String reason
) {}
