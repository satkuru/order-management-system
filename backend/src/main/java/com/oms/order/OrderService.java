package com.oms.order;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OrderService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final CustomerService customerService;
    private final ApplicationEventPublisher eventPublisher;

    public OrderService(OrderRepository orderRepository, ProductRepository productRepository,
                        CustomerService customerService, ApplicationEventPublisher eventPublisher) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.customerService = customerService;
        this.eventPublisher = eventPublisher;
    }

    public List<OrderResponse> findAll(OrderStatus status, UUID customerId) {
        List<Order> orders;
        if (status != null && customerId != null) {
            orders = orderRepository.findByStatusAndCustomerIdOrderByCreatedAtDesc(status, customerId);
        } else if (status != null) {
            orders = orderRepository.findByStatusOrderByCreatedAtDesc(status);
        } else if (customerId != null) {
            orders = orderRepository.findByCustomerIdOrderByCreatedAtDesc(customerId);
        } else {
            orders = orderRepository.findAllByOrderByCreatedAtDesc();
        }
        return orders.stream().map(OrderResponse::from).toList();
    }

    public OrderResponse findById(UUID id) {
        return OrderResponse.from(getEntity(id));
    }

    public boolean exists(UUID id) {
        return orderRepository.existsById(id);
    }

    /** Creates an order and reserves stock for every line. Insufficient stock results in 409. */
    @Transactional
    public OrderResponse create(CreateOrderRequest request) {
        Customer customer = customerService.getEntity(request.customerId());

        // Merge duplicate product lines, preserving request order.
        Map<UUID, Integer> quantities = new LinkedHashMap<>();
        for (OrderItemRequest item : request.items()) {
            quantities.merge(item.productId(), item.quantity(), Integer::sum);
        }

        Map<UUID, Product> products = productRepository.findAllByIdForUpdate(quantities.keySet()).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        Order order = new Order(customer);
        quantities.forEach((productId, quantity) -> {
            Product product = products.get(productId);
            if (product == null) {
                throw NotFoundException.of("Product", productId);
            }
            product.reserveStock(quantity);
            order.addItem(new OrderItem(product.getId(), product.getName(), quantity, product.getPrice()));
        });

        Order saved = orderRepository.saveAndFlush(order);
        publish(saved, OrderEventType.ORDER_CREATED);
        return OrderResponse.from(saved);
    }

    @Transactional
    public OrderResponse changeStatus(UUID id, OrderStatus target) {
        Order order = getEntity(id);
        if (target == OrderStatus.CANCELLED) {
            return cancel(order);
        }
        order.changeStatus(target);
        Order saved = orderRepository.saveAndFlush(order);
        publish(saved, OrderEventType.ORDER_STATUS_CHANGED);
        return OrderResponse.from(saved);
    }

    @Transactional
    public OrderResponse cancel(UUID id) {
        return cancel(getEntity(id));
    }

    private OrderResponse cancel(Order order) {
        order.changeStatus(OrderStatus.CANCELLED);

        Map<UUID, Integer> quantities = order.getItems().stream()
                .collect(Collectors.toMap(OrderItem::getProductId, OrderItem::getQuantity, Integer::sum));
        productRepository.findAllByIdForUpdate(quantities.keySet())
                .forEach(p -> p.restoreStock(quantities.get(p.getId())));

        Order saved = orderRepository.saveAndFlush(order);
        publish(saved, OrderEventType.ORDER_CANCELLED);
        return OrderResponse.from(saved);
    }

    private Order getEntity(UUID id) {
        return orderRepository.findWithDetailsById(id).orElseThrow(() -> NotFoundException.of("Order", id));
    }

    private void publish(Order order, OrderEventType type) {
        eventPublisher.publishEvent(OrderEvent.of(type, order.getId(), order.getCustomer().getId(),
                order.getStatus(), order.getTotalAmount()));
    }
}
