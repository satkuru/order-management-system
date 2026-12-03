package com.oms.events;

import com.oms.config.OmsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * Forwards {@link OrderEvent}s to Kafka only once the surrounding database transaction has committed,
 * so consumers never see events for changes that were rolled back.
 */
@Component
public class OrderEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderEventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;
    private final String topic;

    public OrderEventPublisher(KafkaTemplate<String, String> kafkaTemplate, JsonMapper jsonMapper,
                               OmsProperties properties) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
        this.topic = properties.kafka().topic();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderEvent(OrderEvent event) {
        try {
            String payload = jsonMapper.writeValueAsString(event);
            kafkaTemplate.send(topic, event.orderId().toString(), payload)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish {} for order {}", event.eventType(), event.orderId(), ex);
                        } else {
                            log.info("Published {} for order {} (partition {}, offset {})", event.eventType(),
                                    event.orderId(), result.getRecordMetadata().partition(),
                                    result.getRecordMetadata().offset());
                        }
                    });
        } catch (RuntimeException ex) {
            // The DB change is already committed; never fail the HTTP request because Kafka is unavailable.
            log.error("Failed to publish {} for order {}", event.eventType(), event.orderId(), ex);
        }
    }
}
