package com.oms.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.oms.TestFixtures;
import com.oms.common.ConflictException;
import org.junit.jupiter.api.Test;

class ProductTest {

    @Test
    void reserveAndRestoreStock() {
        Product p = TestFixtures.mouse(5);
        p.reserveStock(5);
        assertThat(p.getStockQuantity()).isZero();
        p.restoreStock(3);
        assertThat(p.getStockQuantity()).isEqualTo(3);
    }

    @Test
    void reservingMoreThanAvailableIsConflict() {
        Product p = TestFixtures.mouse(2);
        assertThatThrownBy(() -> p.reserveStock(3))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("requested 3, available 2");
        assertThat(p.getStockQuantity()).isEqualTo(2);
    }

    @Test
    void nonPositiveQuantitiesRejected() {
        Product p = TestFixtures.mouse(2);
        assertThatThrownBy(() -> p.reserveStock(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> p.restoreStock(-1)).isInstanceOf(IllegalArgumentException.class);
    }
}
