package com.oms.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.oms.order.OrderStatus;
import java.math.BigDecimal;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import tools.jackson.databind.json.JsonMapper;

/** Verifies the JSON wire format round-trips between publisher and consumer. */
class OrderEventConsumerTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().findAndAddModules().build();
    private final OrderEventLogService logService = Mockito.mock(OrderEventLogService.class);
    private final OrderEventConsumer consumer = new OrderEventConsumer(logService, jsonMapper);

    @Test
    void parsesPublishedPayloadAndRecordsIt() {
        OrderEvent event = OrderEvent.of(OrderEventType.ORDER_STATUS_CHANGED, UUID.randomUUID(), UUID.randomUUID(),
                OrderStatus.CONFIRMED, new BigDecimal("59.98"));
        String payload = jsonMapper.writeValueAsString(event);

        assertThat(payload).contains("\"eventType\":\"ORDER_STATUS_CHANGED\"", "\"status\":\"CONFIRMED\"",
                "\"totalAmount\":59.98");

        consumer.onMessage(new ConsumerRecord<>("order-events", 0, 0L, event.orderId().toString(), payload));

        ArgumentCaptor<OrderEvent> captor = ArgumentCaptor.forClass(OrderEvent.class);
        verify(logService).record(captor.capture(), eq(payload));
        assertThat(captor.getValue()).isEqualTo(event);
    }

    @Test
    void malformedPayloadIsSkipped() {
        consumer.onMessage(new ConsumerRecord<>("order-events", 0, 1L, "k", "{not json"));
        verify(logService, never()).record(any(), anyString());
    }
}
