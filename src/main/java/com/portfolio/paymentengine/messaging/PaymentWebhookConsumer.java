package com.portfolio.paymentengine.messaging;

import com.portfolio.paymentengine.controller.WebhookController;
import com.portfolio.paymentengine.dto.PaymentWebhookEvent;
import com.portfolio.paymentengine.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentWebhookConsumer {

    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;

    @RetryableTopic(
            attempts = "3",
            backOff = @BackOff(delay = 2000, multiplier = 2.0),
            topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE
    )
    @KafkaListener(topics = WebhookController.WEBHOOK_TOPIC, groupId = "payment-webhook-group")
    public void handleWebhook(String payload, @Header(KafkaHeaders.RECEIVED_TOPIC) String topic) {
        PaymentWebhookEvent event = objectMapper.readValue(payload, PaymentWebhookEvent.class);
        log.info("Processing webhook event {} from topic {}", event.eventId(), topic);

        paymentService.processWebhookStatusUpdate(
                event.paymentId(),
                event.newStatus(),
                event.providerRef(),
                event.reason()
        );
        log.info("Successfully updated payment {} to {}", event.paymentId(), event.newStatus());
    }

    @DltHandler
    public void handleDeadLetter(String payload, @Header(KafkaHeaders.RECEIVED_TOPIC) String topic) {
        log.error("ALERT: Webhook event exhausted all retries and landed in DLQ [{}]: {}", topic, payload);
    }
}
