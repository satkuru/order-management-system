package com.oms.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.oms.TestFixtures;
import com.oms.common.ConflictException;
import com.oms.common.NotFoundException;
import com.oms.product.ProductDtos.ProductRequest;
import com.oms.product.ProductDtos.ProductResponse;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    ProductRepository repository;

    @InjectMocks
    ProductService service;

    @Test
    void createTrimsAndSaves() {
        when(repository.existsBySku("NEW-1")).thenReturn(false);
        when(repository.saveAndFlush(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            TestFixtures.assignId(p, UUID.randomUUID());
            return p;
        });

        ProductResponse res = service.create(new ProductRequest("  NEW-1 ", " Widget ", new BigDecimal("9.99"), 3));

        ArgumentCaptor<Product> saved = ArgumentCaptor.forClass(Product.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getSku()).isEqualTo("NEW-1");
        assertThat(saved.getValue().getName()).isEqualTo("Widget");
        assertThat(res.id()).isNotNull();
        assertThat(res.price()).isEqualByComparingTo("9.99");
        assertThat(res.stockQuantity()).isEqualTo(3);
    }

    @Test
    void createWithDuplicateSkuIsConflict() {
        when(repository.existsBySku("MOUSE-001")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new ProductRequest("MOUSE-001", "Dup", BigDecimal.ONE, 1)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("MOUSE-001");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void updateWithSkuOfAnotherProductIsConflict() {
        Product mouse = TestFixtures.mouse(10);
        when(repository.findById(TestFixtures.MOUSE_ID)).thenReturn(Optional.of(mouse));
        when(repository.existsBySkuAndIdNot("KEYB-001", TestFixtures.MOUSE_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.update(TestFixtures.MOUSE_ID,
                new ProductRequest("KEYB-001", "Mouse", BigDecimal.TEN, 1)))
                .isInstanceOf(ConflictException.class);
        assertThat(mouse.getSku()).isEqualTo("MOUSE-001");
    }

    @Test
    void updateKeepingOwnSkuSucceeds() {
        Product mouse = TestFixtures.mouse(10);
        when(repository.findById(TestFixtures.MOUSE_ID)).thenReturn(Optional.of(mouse));
        when(repository.existsBySkuAndIdNot("MOUSE-001", TestFixtures.MOUSE_ID)).thenReturn(false);
        when(repository.saveAndFlush(mouse)).thenReturn(mouse);

        ProductResponse res = service.update(TestFixtures.MOUSE_ID,
                new ProductRequest("MOUSE-001", "Better Mouse", new BigDecimal("31.00"), 7));

        assertThat(res.name()).isEqualTo("Better Mouse");
        assertThat(res.price()).isEqualByComparingTo("31.00");
        assertThat(res.stockQuantity()).isEqualTo(7);
    }

    @Test
    void unknownProductIsNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(id)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.update(id, new ProductRequest("X", "X", BigDecimal.ONE, 1)))
                .isInstanceOf(NotFoundException.class);
    }
}
