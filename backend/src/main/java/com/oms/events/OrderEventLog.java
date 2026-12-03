package com.oms.events;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/** An order event as received by the {@code order-notifications} consumer. */
@Entity
@Table(name = "order_event_log")
public class OrderEventLog implements Persistable<UUID> {

    @Id
    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 40)
    private OrderEventType eventType;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "total_amount", precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(nullable = false, columnDefinition = "text")
    private String payload;

    protected OrderEventLog() {
    }

    public OrderEventLog(OrderEvent event, String payload) {
        this.eventId = event.eventId();
        this.orderId = event.orderId();
        this.eventType = event.eventType();
        this.status = event.status().name();
        this.customerId = event.customerId();
        this.totalAmount = event.totalAmount();
        this.occurredAt = event.occurredAt();
        this.receivedAt = Instant.now();
        this.payload = payload;
    }

    @Override
    public UUID getId() {
        return eventId;
    }

    /** Always new: rows are insert-only, so skip the merge/select Spring Data would otherwise do. */
    @Override
    public boolean isNew() {
        return true;
    }

    public UUID getEventId() {
        return eventId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public OrderEventType getEventType() {
        return eventType;
    }

    public String getStatus() {
        return status;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public String getPayload() {
        return payload;
    }
}
