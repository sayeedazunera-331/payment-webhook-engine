package com.portfolio.paymentengine.dto;

import java.math.BigDecimal;

public record CreatePaymentRequest(
        String merchantId,
        BigDecimal amount,
        String currency
) {}
