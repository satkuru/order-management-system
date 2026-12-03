package com.oms.events;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderEventLogRepository extends JpaRepository<OrderEventLog, UUID> {

    List<OrderEventLog> findByOrderIdOrderByOccurredAtAsc(UUID orderId);
}
