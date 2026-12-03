package com.oms.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.oms.order.OrderStatus;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderEventLogServiceTest {

    @Mock
    OrderEventLogRepository repository;

    @InjectMocks
    OrderEventLogService service;

    private final OrderEvent event = OrderEvent.of(OrderEventType.ORDER_CREATED, UUID.randomUUID(),
            UUID.randomUUID(), OrderStatus.CREATED, new BigDecimal("10.00"));

    @Test
    void recordsNewEvent() {
        when(repository.existsById(event.eventId())).thenReturn(false);

        assertThat(service.record(event, "{}")).isTrue();
        verify(repository).save(any(OrderEventLog.class));
    }

    @Test
    void duplicateEventIsIgnored() {
        when(repository.existsById(event.eventId())).thenReturn(true);

        assertThat(service.record(event, "{}")).isFalse();
        verify(repository, never()).save(any());
    }
}
