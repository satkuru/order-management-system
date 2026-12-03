package com.oms.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderEventLogResponse(UUID eventId, OrderEventType eventType, UUID orderId, UUID customerId,
                                    String status, BigDecimal totalAmount, Instant occurredAt,
                                    Instant receivedAt) {

    public static OrderEventLogResponse from(OrderEventLog e) {
        return new OrderEventLogResponse(e.getEventId(), e.getEventType(), e.getOrderId(), e.getCustomerId(),
                e.getStatus(), e.getTotalAmount(), e.getOccurredAt(), e.getReceivedAt());
    }
}
