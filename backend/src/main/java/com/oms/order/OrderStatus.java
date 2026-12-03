package com.oms.order;

import java.util.EnumSet;
import java.util.Set;

/**
 * Order lifecycle: CREATED -> CONFIRMED -> SHIPPED -> DELIVERED; CREATED|CONFIRMED -> CANCELLED.
 */
public enum OrderStatus {
    CREATED,
    CONFIRMED,
    SHIPPED,
    DELIVERED,
    CANCELLED;

    public Set<OrderStatus> allowedTransitions() {
        return switch (this) {
            case CREATED -> EnumSet.of(CONFIRMED, CANCELLED);
            case CONFIRMED -> EnumSet.of(SHIPPED, CANCELLED);
            case SHIPPED -> EnumSet.of(DELIVERED);
            case DELIVERED, CANCELLED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    public boolean canTransitionTo(OrderStatus target) {
        return target != null && allowedTransitions().contains(target);
    }

    public boolean isCancellable() {
        return canTransitionTo(CANCELLED);
    }
}
