package com.oms.order;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OrderStatusTest {

    @ParameterizedTest(name = "{0} -> {1} allowed={2}")
    @CsvSource({
            "CREATED, CONFIRMED, true",
            "CREATED, CANCELLED, true",
            "CREATED, SHIPPED, false",
            "CREATED, DELIVERED, false",
            "CREATED, CREATED, false",
            "CONFIRMED, SHIPPED, true",
            "CONFIRMED, CANCELLED, true",
            "CONFIRMED, CREATED, false",
            "SHIPPED, DELIVERED, true",
            "SHIPPED, CANCELLED, false",
            "DELIVERED, CANCELLED, false",
            "DELIVERED, SHIPPED, false",
            "CANCELLED, CREATED, false",
            "CANCELLED, CONFIRMED, false"
    })
    void transitions(OrderStatus from, OrderStatus to, boolean allowed) {
        assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
    }

    @Test
    void nullTargetIsNeverAllowed() {
        assertThat(OrderStatus.CREATED.canTransitionTo(null)).isFalse();
    }

    @Test
    void onlyCreatedAndConfirmedAreCancellable() {
        assertThat(OrderStatus.CREATED.isCancellable()).isTrue();
        assertThat(OrderStatus.CONFIRMED.isCancellable()).isTrue();
        assertThat(OrderStatus.SHIPPED.isCancellable()).isFalse();
        assertThat(OrderStatus.DELIVERED.isCancellable()).isFalse();
        assertThat(OrderStatus.CANCELLED.isCancellable()).isFalse();
    }
}
