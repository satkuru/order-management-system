package com.oms.order;

import static com.oms.TestFixtures.CUSTOMER_ID;
import static com.oms.TestFixtures.KEYBOARD_ID;
import static com.oms.TestFixtures.MOUSE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.oms.TestFixtures;
import com.oms.common.ConflictException;
import com.oms.common.NotFoundException;
import com.oms.customer.Customer;
import com.oms.customer.CustomerService;
import com.oms.events.OrderEvent;
import com.oms.events.OrderEventType;
import com.oms.order.OrderDtos.CreateOrderRequest;
import com.oms.order.OrderDtos.OrderItemRequest;
import com.oms.order.OrderDtos.OrderResponse;
import com.oms.product.Product;
import com.oms.product.ProductRepository;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    private static final UUID ORDER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000aa");

    @Mock
    OrderRepository orderRepository;
    @Mock
    ProductRepository productRepository;
    @Mock
    CustomerService customerService;
    @Mock
    ApplicationEventPublisher eventPublisher;

    @InjectMocks
    OrderService service;

    @Captor
    ArgumentCaptor<OrderEvent> eventCaptor;

    Customer ada;

    @BeforeEach
    void setUp() {
        ada = TestFixtures.ada();
    }

    /** Simulates JPA assigning an id on save. */
    private void saveAssignsId() {
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            if (o.getId() == null) {
                TestFixtures.assignId(o, ORDER_ID);
            }
            return o;
        });
    }

    private void productsInDb(Product... products) {
        when(productRepository.findAllByIdForUpdate(anyCollection())).thenReturn(List.of(products));
    }

    @Nested
    class Create {

        @Test
        void computesTotalsDecrementsStockAndPublishesCreatedEvent() {
            Product mouse = TestFixtures.mouse(100);
            Product keyboard = TestFixtures.keyboard(50);
            when(customerService.getEntity(CUSTOMER_ID)).thenReturn(ada);
            productsInDb(mouse, keyboard);
            saveAssignsId();

            OrderResponse res = service.create(new CreateOrderRequest(CUSTOMER_ID, List.of(
                    new OrderItemRequest(MOUSE_ID, 2),
                    new OrderItemRequest(KEYBOARD_ID, 1))));

            assertThat(res.id()).isEqualTo(ORDER_ID);
            assertThat(res.status()).isEqualTo(OrderStatus.CREATED);
            assertThat(res.customerId()).isEqualTo(CUSTOMER_ID);
            assertThat(res.customerName()).isEqualTo("Ada Lovelace");
            assertThat(res.items()).hasSize(2);
            assertThat(res.items().get(0).productName()).isEqualTo("Wireless Mouse");
            assertThat(res.items().get(0).unitPrice()).isEqualByComparingTo("29.99");
            assertThat(res.items().get(0).lineTotal()).isEqualByComparingTo("59.98");
            assertThat(res.items().get(1).lineTotal()).isEqualByComparingTo("89.50");
            assertThat(res.totalAmount()).isEqualByComparingTo("149.48");

            assertThat(mouse.getStockQuantity()).isEqualTo(98);
            assertThat(keyboard.getStockQuantity()).isEqualTo(49);

            verify(eventPublisher).publishEvent(eventCaptor.capture());
            OrderEvent event = eventCaptor.getValue();
            assertThat(event.eventType()).isEqualTo(OrderEventType.ORDER_CREATED);
            assertThat(event.orderId()).isEqualTo(ORDER_ID);
            assertThat(event.customerId()).isEqualTo(CUSTOMER_ID);
            assertThat(event.status()).isEqualTo(OrderStatus.CREATED);
            assertThat(event.totalAmount()).isEqualByComparingTo("149.48");
            assertThat(event.eventId()).isNotNull();
            assertThat(event.occurredAt()).isNotNull();
        }

        @Test
        @SuppressWarnings("unchecked")
        void mergesDuplicateProductLines() {
            Product mouse = TestFixtures.mouse(10);
            when(customerService.getEntity(CUSTOMER_ID)).thenReturn(ada);
            productsInDb(mouse);
            saveAssignsId();

            OrderResponse res = service.create(new CreateOrderRequest(CUSTOMER_ID, List.of(
                    new OrderItemRequest(MOUSE_ID, 2),
                    new OrderItemRequest(MOUSE_ID, 3))));

            assertThat(res.items()).singleElement().satisfies(i -> {
                assertThat(i.quantity()).isEqualTo(5);
                assertThat(i.lineTotal()).isEqualByComparingTo("149.95");
            });
            assertThat(mouse.getStockQuantity()).isEqualTo(5);
            ArgumentCaptor<Collection<UUID>> ids = ArgumentCaptor.forClass(Collection.class);
            verify(productRepository).findAllByIdForUpdate(ids.capture());
            assertThat(ids.getValue()).containsExactly(MOUSE_ID);
        }

        @Test
        void insufficientStockThrowsConflictAndPublishesNothing() {
            Product mouse = TestFixtures.mouse(1);
            when(customerService.getEntity(CUSTOMER_ID)).thenReturn(ada);
            productsInDb(mouse);

            assertThatThrownBy(() -> service.create(new CreateOrderRequest(CUSTOMER_ID,
                    List.of(new OrderItemRequest(MOUSE_ID, 2)))))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("Insufficient stock")
                    .hasMessageContaining("MOUSE-001");

            assertThat(mouse.getStockQuantity()).isEqualTo(1);
            verify(orderRepository, never()).saveAndFlush(any());
            verify(eventPublisher, never()).publishEvent(any(Object.class));
        }

        @Test
        void exactStockIsAllowed() {
            Product mouse = TestFixtures.mouse(2);
            when(customerService.getEntity(CUSTOMER_ID)).thenReturn(ada);
            productsInDb(mouse);
            saveAssignsId();

            service.create(new CreateOrderRequest(CUSTOMER_ID, List.of(new OrderItemRequest(MOUSE_ID, 2))));

            assertThat(mouse.getStockQuantity()).isZero();
        }

        @Test
        void unknownProductThrowsNotFound() {
            when(customerService.getEntity(CUSTOMER_ID)).thenReturn(ada);
            productsInDb(); // nothing found
            UUID unknown = UUID.randomUUID();

            assertThatThrownBy(() -> service.create(new CreateOrderRequest(CUSTOMER_ID,
                    List.of(new OrderItemRequest(unknown, 1)))))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessageContaining(unknown.toString());
            verify(orderRepository, never()).saveAndFlush(any());
            verify(eventPublisher, never()).publishEvent(any(Object.class));
        }

        @Test
        void unknownCustomerThrowsNotFound() {
            UUID unknown = UUID.randomUUID();
            when(customerService.getEntity(unknown)).thenThrow(NotFoundException.of("Customer", unknown));

            assertThatThrownBy(() -> service.create(new CreateOrderRequest(unknown,
                    List.of(new OrderItemRequest(MOUSE_ID, 1)))))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessageContaining("Customer");
            verify(productRepository, never()).findAllByIdForUpdate(anyCollection());
            verify(eventPublisher, never()).publishEvent(any(Object.class));
        }
    }

    @Nested
    class ChangeStatus {

        private Order existing(OrderStatus status, Product... products) {
            OrderItem[] items = new OrderItem[products.length];
            for (int i = 0; i < products.length; i++) {
                Product p = products[i];
                items[i] = new OrderItem(p.getId(), p.getName(), 2, p.getPrice());
            }
            Order o = TestFixtures.order(ORDER_ID, ada, items);
            org.springframework.test.util.ReflectionTestUtils.setField(o, "status", status);
            when(orderRepository.findWithDetailsById(ORDER_ID)).thenReturn(Optional.of(o));
            return o;
        }

        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource({"CREATED, CONFIRMED", "CONFIRMED, SHIPPED", "SHIPPED, DELIVERED"})
        void validTransitionIsAppliedAndPublished(OrderStatus from, OrderStatus to) {
            existing(from, TestFixtures.mouse(10));
            saveAssignsId();

            OrderResponse res = service.changeStatus(ORDER_ID, to);

            assertThat(res.status()).isEqualTo(to);
            verify(eventPublisher).publishEvent(eventCaptor.capture());
            assertThat(eventCaptor.getValue().eventType()).isEqualTo(OrderEventType.ORDER_STATUS_CHANGED);
            assertThat(eventCaptor.getValue().status()).isEqualTo(to);
            verify(productRepository, never()).findAllByIdForUpdate(anyCollection());
        }

        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource({"CREATED, SHIPPED", "CREATED, DELIVERED", "SHIPPED, CONFIRMED", "DELIVERED, SHIPPED",
                "CANCELLED, CONFIRMED", "SHIPPED, CANCELLED", "DELIVERED, CANCELLED", "CANCELLED, CANCELLED"})
        void invalidTransitionThrowsConflict(OrderStatus from, OrderStatus to) {
            Order o = existing(from, TestFixtures.mouse(10));

            assertThatThrownBy(() -> service.changeStatus(ORDER_ID, to))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining(from.name())
                    .hasMessageContaining(to.name());

            assertThat(o.getStatus()).isEqualTo(from);
            verify(orderRepository, never()).saveAndFlush(any());
            verify(eventPublisher, never()).publishEvent(any(Object.class));
        }

        @Test
        void patchToCancelledRestoresStockAndPublishesCancelledEvent() {
            Product mouse = TestFixtures.mouse(10);
            existing(OrderStatus.CONFIRMED, mouse);
            productsInDb(mouse);
            saveAssignsId();

            OrderResponse res = service.changeStatus(ORDER_ID, OrderStatus.CANCELLED);

            assertThat(res.status()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(mouse.getStockQuantity()).isEqualTo(12);
            verify(eventPublisher).publishEvent(eventCaptor.capture());
            assertThat(eventCaptor.getValue().eventType()).isEqualTo(OrderEventType.ORDER_CANCELLED);
        }

        @Test
        void cancelRestoresStockForEveryItem() {
            Product mouse = TestFixtures.mouse(10);
            Product keyboard = TestFixtures.keyboard(5);
            existing(OrderStatus.CREATED, mouse, keyboard);
            productsInDb(mouse, keyboard);
            saveAssignsId();

            OrderResponse res = service.cancel(ORDER_ID);

            assertThat(res.status()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(mouse.getStockQuantity()).isEqualTo(12);
            assertThat(keyboard.getStockQuantity()).isEqualTo(7);
            verify(eventPublisher).publishEvent(eventCaptor.capture());
            OrderEvent ev = eventCaptor.getValue();
            assertThat(ev.eventType()).isEqualTo(OrderEventType.ORDER_CANCELLED);
            assertThat(ev.status()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(ev.totalAmount()).isEqualByComparingTo(new BigDecimal("238.98"));
        }

        @Test
        void cancellingShippedOrderIsConflictAndStockUntouched() {
            Product mouse = TestFixtures.mouse(10);
            existing(OrderStatus.SHIPPED, mouse);

            assertThatThrownBy(() -> service.cancel(ORDER_ID)).isInstanceOf(ConflictException.class);

            assertThat(mouse.getStockQuantity()).isEqualTo(10);
            verify(productRepository, never()).findAllByIdForUpdate(anyCollection());
            verify(eventPublisher, never()).publishEvent(any(Object.class));
        }

        @Test
        void unknownOrderThrowsNotFound() {
            when(orderRepository.findWithDetailsById(ORDER_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.changeStatus(ORDER_ID, OrderStatus.CONFIRMED))
                    .isInstanceOf(NotFoundException.class);
            assertThatThrownBy(() -> service.cancel(ORDER_ID)).isInstanceOf(NotFoundException.class);
            assertThatThrownBy(() -> service.findById(ORDER_ID)).isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    class Queries {

        @Test
        void findAllDelegatesToMatchingRepositoryQuery() {
            Order o = TestFixtures.order(ORDER_ID, ada);
            when(orderRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(o));
            when(orderRepository.findByStatusOrderByCreatedAtDesc(OrderStatus.CREATED)).thenReturn(List.of(o));
            when(orderRepository.findByCustomerIdOrderByCreatedAtDesc(CUSTOMER_ID)).thenReturn(List.of());
            when(orderRepository.findByStatusAndCustomerIdOrderByCreatedAtDesc(OrderStatus.SHIPPED, CUSTOMER_ID))
                    .thenReturn(List.of());

            assertThat(service.findAll(null, null)).extracting(OrderResponse::id).containsExactly(ORDER_ID);
            assertThat(service.findAll(OrderStatus.CREATED, null)).hasSize(1);
            assertThat(service.findAll(null, CUSTOMER_ID)).isEmpty();
            assertThat(service.findAll(OrderStatus.SHIPPED, CUSTOMER_ID)).isEmpty();
        }

        @Test
        void existsDelegates() {
            when(orderRepository.existsById(ORDER_ID)).thenReturn(true);
            assertThat(service.exists(ORDER_ID)).isTrue();
            assertThat(service.exists(UUID.randomUUID())).isFalse();
        }
    }
}
