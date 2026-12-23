package com.portfolio.paymentengine.service;

import com.portfolio.paymentengine.dto.PaymentResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String PREFIX = "idempotency:payment:";
    private static final String IN_PROGRESS = "IN_PROGRESS";
    private static final Duration LOCK_TTL = Duration.ofSeconds(30);
    private static final Duration RESPONSE_TTL = Duration.ofHours(24);

    public boolean tryAcquireLock(String idempotencyKey) {
        Boolean acquired = redisTemplate.opsForValue()
                .setIfAbsent(PREFIX + idempotencyKey, IN_PROGRESS, LOCK_TTL);
        return Boolean.TRUE.equals(acquired);
    }

    public Optional<PaymentResponse> getCachedResponse(String idempotencyKey) {
        String value = redisTemplate.opsForValue().get(PREFIX + idempotencyKey);
        if (value == null || IN_PROGRESS.equals(value)) {
            return Optional.empty();
        }
        return Optional.of(objectMapper.readValue(value, PaymentResponse.class));
    }

    public void saveResponse(String idempotencyKey, PaymentResponse response) {
        String json = objectMapper.writeValueAsString(response);
        redisTemplate.opsForValue().set(PREFIX + idempotencyKey, json, RESPONSE_TTL);
    }

    public void releaseLock(String idempotencyKey) {
        redisTemplate.delete(PREFIX + idempotencyKey);
    }
}

