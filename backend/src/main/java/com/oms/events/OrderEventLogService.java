package com.oms.events;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderEventLogService {

    private final OrderEventLogRepository repository;

    public OrderEventLogService(OrderEventLogRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<OrderEventLogResponse> findByOrderId(UUID orderId) {
        return repository.findByOrderIdOrderByOccurredAtAsc(orderId).stream()
                .map(OrderEventLogResponse::from)
                .toList();
    }

    /** Stores an event idempotently; returns false if it had already been recorded. */
    @Transactional
    public boolean record(OrderEvent event, String payload) {
        if (repository.existsById(event.eventId())) {
            return false;
        }
        repository.save(new OrderEventLog(event, payload));
        return true;
    }
}
