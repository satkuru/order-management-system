package com.oms.order;

import com.oms.common.NotFoundException;
import com.oms.events.OrderEventLogService;
import com.oms.events.OrderEventLogResponse;
import com.oms.order.OrderDtos.CreateOrderRequest;
import com.oms.order.OrderDtos.OrderResponse;
import com.oms.order.OrderDtos.UpdateStatusRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final OrderEventLogService eventLogService;

    public OrderController(OrderService orderService, OrderEventLogService eventLogService) {
        this.orderService = orderService;
        this.eventLogService = eventLogService;
    }

    @GetMapping
    public List<OrderResponse> list(@RequestParam(required = false) OrderStatus status,
                                    @RequestParam(required = false) UUID customerId) {
        return orderService.findAll(status, customerId);
    }

    @GetMapping("/{id}")
    public OrderResponse get(@PathVariable UUID id) {
        return orderService.findById(id);
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody CreateOrderRequest request) {
        OrderResponse created = orderService.create(request);
        return ResponseEntity.created(URI.create("/api/orders/" + created.id())).body(created);
    }

    @PatchMapping("/{id}/status")
    public OrderResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody UpdateStatusRequest request) {
        return orderService.changeStatus(id, request.status());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancel(@PathVariable UUID id) {
        orderService.cancel(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/events")
    public List<OrderEventLogResponse> events(@PathVariable UUID id) {
        if (!orderService.exists(id)) {
            throw NotFoundException.of("Order", id);
        }
        return eventLogService.findByOrderId(id);
    }
}
