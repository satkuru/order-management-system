package com.oms.events;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Notification consumer: logs order events and stores them in {@code order_event_log}. */
@Component
public class OrderEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderEventConsumer.class);

    private final OrderEventLogService eventLogService;
    private final JsonMapper jsonMapper;

    public OrderEventConsumer(OrderEventLogService eventLogService, JsonMapper jsonMapper) {
        this.eventLogService = eventLogService;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(topics = "${oms.kafka.topic:order-events}", groupId = "${oms.kafka.consumer-group:order-notifications}")
    public void onMessage(ConsumerRecord<String, String> record) {
        OrderEvent event;
        try {
            event = jsonMapper.readValue(record.value(), OrderEvent.class);
        } catch (JacksonException ex) {
            log.warn("Skipping malformed order event at {}-{}@{}: {}", record.topic(), record.partition(),
                    record.offset(), ex.getOriginalMessage());
            return;
        }
        boolean stored = eventLogService.record(event, record.value());
        if (stored) {
            log.info("Notification: order {} -> {} ({})", event.orderId(), event.status(), event.eventType());
        } else {
            log.debug("Duplicate order event {} ignored", event.eventId());
        }
    }
}
