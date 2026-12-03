package com.oms.order;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.oms.common.ConflictException;
import com.oms.common.NotFoundException;
import com.oms.events.OrderEventLogResponse;
import com.oms.events.OrderEventLogService;
import com.oms.events.OrderEventType;
import com.oms.order.OrderDtos.CreateOrderRequest;
import com.oms.order.OrderDtos.OrderItemResponse;
import com.oms.order.OrderDtos.OrderResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import com.oms.WebSliceTestConfig;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(OrderController.class)
@Import(WebSliceTestConfig.class)
class OrderControllerTest {

    private static final UUID ORDER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
    private static final UUID CUSTOMER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID MOUSE_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    OrderService orderService;

    @MockitoBean
    OrderEventLogService eventLogService;

    private static OrderResponse order(OrderStatus status) {
        return new OrderResponse(ORDER_ID, CUSTOMER_ID, "Ada", status, new BigDecimal("59.98"),
                List.of(new OrderItemResponse(UUID.randomUUID(), MOUSE_ID, "Mouse", 2,
                        new BigDecimal("29.99"), new BigDecimal("59.98"))),
                NOW, NOW);
    }

    @Test
    void createReturns201WithLocationAndBody() throws Exception {
        when(orderService.create(any(CreateOrderRequest.class))).thenReturn(order(OrderStatus.CREATED));

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"customerId":"%s","items":[{"productId":"%s","quantity":2}]}
                        """.formatted(CUSTOMER_ID, MOUSE_ID)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/orders/" + ORDER_ID))
                .andExpect(jsonPath("$.id").value(ORDER_ID.toString()))
                .andExpect(jsonPath("$.customerName").value("Ada"))
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.totalAmount").value(59.98))
                .andExpect(jsonPath("$.items[0].lineTotal").value(59.98))
                .andExpect(jsonPath("$.createdAt").value("2026-12-03T10:00:00Z"));
    }

    @Test
    void createWithEmptyItemsAndMissingCustomerIs400WithErrors() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{\"items\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.customerId").exists())
                .andExpect(jsonPath("$.errors.items").exists());
        verifyNoInteractions(orderService);
    }

    @Test
    void createWithInvalidQuantityReportsNestedField() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"customerId":"%s","items":[{"productId":"%s","quantity":0}]}
                        """.formatted(CUSTOMER_ID, MOUSE_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['items[0].quantity']").exists());
    }

    @Test
    void malformedJsonIs400ProblemDetail() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{oops"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void insufficientStockIs409ProblemDetail() throws Exception {
        when(orderService.create(any())).thenThrow(new ConflictException("Insufficient stock for product MOUSE-001"));

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"customerId":"%s","items":[{"productId":"%s","quantity":999}]}
                        """.formatted(CUSTOMER_ID, MOUSE_ID)))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value(containsString("Insufficient stock")));
    }

    @Test
    void getUnknownOrderIs404ProblemDetail() throws Exception {
        when(orderService.findById(ORDER_ID)).thenThrow(NotFoundException.of("Order", ORDER_ID));

        mvc.perform(get("/api/orders/{id}", ORDER_ID))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value(containsString(ORDER_ID.toString())));
    }

    @Test
    void invalidUuidIs400() throws Exception {
        mvc.perform(get("/api/orders/not-a-uuid")).andExpect(status().isBadRequest());
    }

    @Test
    void listPassesFilters() throws Exception {
        when(orderService.findAll(OrderStatus.CONFIRMED, CUSTOMER_ID)).thenReturn(List.of(order(OrderStatus.CONFIRMED)));

        mvc.perform(get("/api/orders").param("status", "CONFIRMED").param("customerId", CUSTOMER_ID.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("CONFIRMED"));
    }

    @Test
    void listWithoutFilters() throws Exception {
        when(orderService.findAll(null, null)).thenReturn(List.of());
        mvc.perform(get("/api/orders")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void listWithUnknownStatusIs400() throws Exception {
        mvc.perform(get("/api/orders").param("status", "BOGUS")).andExpect(status().isBadRequest());
    }

    @Test
    void patchStatusReturns200() throws Exception {
        when(orderService.changeStatus(ORDER_ID, OrderStatus.CONFIRMED)).thenReturn(order(OrderStatus.CONFIRMED));

        mvc.perform(patch("/api/orders/{id}/status", ORDER_ID).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void patchInvalidTransitionIs409() throws Exception {
        when(orderService.changeStatus(eq(ORDER_ID), eq(OrderStatus.DELIVERED)))
                .thenThrow(new ConflictException("Cannot change order status from CREATED to DELIVERED"));

        mvc.perform(patch("/api/orders/{id}/status", ORDER_ID).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void patchMissingStatusIs400WithErrors() throws Exception {
        mvc.perform(patch("/api/orders/{id}/status", ORDER_ID).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").exists());
    }

    @Test
    void patchUnknownStatusValueIs400() throws Exception {
        mvc.perform(patch("/api/orders/{id}/status", ORDER_ID).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"LOST\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteCancelsAndReturns204() throws Exception {
        mvc.perform(delete("/api/orders/{id}", ORDER_ID)).andExpect(status().isNoContent());
        verify(orderService).cancel(ORDER_ID);
    }

    @Test
    void deleteNonCancellableIs409() throws Exception {
        doThrow(new ConflictException("Cannot change order status from SHIPPED to CANCELLED"))
                .when(orderService).cancel(ORDER_ID);

        mvc.perform(delete("/api/orders/{id}", ORDER_ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("SHIPPED")));
    }

    @Test
    void eventsReturnsHistory() throws Exception {
        when(orderService.exists(ORDER_ID)).thenReturn(true);
        when(eventLogService.findByOrderId(ORDER_ID)).thenReturn(List.of(new OrderEventLogResponse(
                UUID.randomUUID(), OrderEventType.ORDER_CREATED, ORDER_ID, CUSTOMER_ID, "CREATED",
                new BigDecimal("59.98"), NOW, NOW)));

        mvc.perform(get("/api/orders/{id}/events", ORDER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].eventType").value("ORDER_CREATED"))
                .andExpect(jsonPath("$[0].orderId").value(ORDER_ID.toString()))
                .andExpect(jsonPath("$[0].status").value("CREATED"))
                .andExpect(jsonPath("$[0].eventId").exists())
                .andExpect(jsonPath("$[0].customerId").exists())
                .andExpect(jsonPath("$[0].totalAmount").value(59.98))
                .andExpect(jsonPath("$[0].occurredAt").exists())
                .andExpect(jsonPath("$[0].receivedAt").exists());
    }

    @Test
    void eventsForUnknownOrderIs404() throws Exception {
        when(orderService.exists(ORDER_ID)).thenReturn(false);
        mvc.perform(get("/api/orders/{id}/events", ORDER_ID)).andExpect(status().isNotFound());
        verifyNoInteractions(eventLogService);
    }

    @Test
    void unexpectedErrorIs500ProblemDetailWithoutLeakingMessage() throws Exception {
        when(orderService.findById(ORDER_ID)).thenThrow(new IllegalStateException("secret internals"));

        mvc.perform(get("/api/orders/{id}", ORDER_ID))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred"));
    }

    @Test
    void corsPreflightAllowsFrontendOrigin() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/orders")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
    }
}
