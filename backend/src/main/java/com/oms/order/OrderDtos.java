package com.oms.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record CreateOrderRequest(
            @NotNull UUID customerId,
            @NotEmpty List<@Valid @NotNull OrderItemRequest> items) {
    }

    public record OrderItemRequest(
            @NotNull UUID productId,
            @NotNull @Min(1) @Max(10_000) Integer quantity) {
    }

    public record UpdateStatusRequest(@NotNull OrderStatus status) {
    }

    public record OrderItemResponse(UUID id, UUID productId, String productName, int quantity,
                                    BigDecimal unitPrice, BigDecimal lineTotal) {

        static OrderItemResponse from(OrderItem i) {
            return new OrderItemResponse(i.getId(), i.getProductId(), i.getProductName(), i.getQuantity(),
                    i.getUnitPrice(), i.getLineTotal());
        }
    }

    public record OrderResponse(UUID id, UUID customerId, String customerName, OrderStatus status,
                                BigDecimal totalAmount, List<OrderItemResponse> items,
                                Instant createdAt, Instant updatedAt) {

        public static OrderResponse from(Order o) {
            return new OrderResponse(o.getId(), o.getCustomer().getId(), o.getCustomer().getName(),
                    o.getStatus(), o.getTotalAmount(),
                    o.getItems().stream().map(OrderItemResponse::from).toList(),
                    o.getCreatedAt(), o.getUpdatedAt());
        }
    }
}
