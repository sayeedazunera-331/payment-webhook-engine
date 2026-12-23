package com.portfolio.paymentengine.controller;

import com.portfolio.paymentengine.dto.PaymentWebhookEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
@Slf4j
public class WebhookController {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public static final String WEBHOOK_TOPIC = "payment-webhooks";
    private static final String EXPECTED_SECRET = "whsec_test_secret_123";

    @PostMapping("/provider")
    public ResponseEntity<Map<String, String>> receiveWebhook(
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
            @RequestBody PaymentWebhookEvent event) {

        if (!EXPECTED_SECRET.equals(signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid webhook signature"));
        }

        String payload = objectMapper.writeValueAsString(event);
        // Use paymentId as the Kafka message key so all events for the same payment stay ordered in one partition
        kafkaTemplate.send(WEBHOOK_TOPIC, event.paymentId().toString(), payload);
        log.info("Queued webhook event {} for payment {}", event.eventId(), event.paymentId());

        return ResponseEntity.accepted()
                .body(Map.of("status", "QUEUED", "eventId", event.eventId()));
    }
}
