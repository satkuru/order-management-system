package com.oms.product;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.oms.common.ConflictException;
import com.oms.common.NotFoundException;
import com.oms.product.ProductDtos.ProductRequest;
import com.oms.product.ProductDtos.ProductResponse;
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

@WebMvcTest(ProductController.class)
@Import(WebSliceTestConfig.class)
class ProductControllerTest {

    private static final UUID ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ProductService service;

    private static ProductResponse mouse() {
        return new ProductResponse(ID, "MOUSE-001", "Wireless Mouse", new BigDecimal("29.99"), 100,
                Instant.parse("2026-12-03T10:00:00Z"));
    }

    @Test
    void listReturnsProducts() throws Exception {
        when(service.findAll()).thenReturn(List.of(mouse()));
        mvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].sku").value("MOUSE-001"))
                .andExpect(jsonPath("$[0].price").value(29.99))
                .andExpect(jsonPath("$[0].stockQuantity").value(100));
    }

    @Test
    void createReturns201WithLocation() throws Exception {
        when(service.create(any(ProductRequest.class))).thenReturn(mouse());

        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"MOUSE-001\",\"name\":\"Wireless Mouse\",\"price\":29.99,\"stockQuantity\":100}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/products/" + ID))
                .andExpect(jsonPath("$.id").value(ID.toString()));
    }

    @Test
    void createInvalidIs400WithFieldErrors() throws Exception {
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"\",\"name\":\" \",\"price\":-1,\"stockQuantity\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.sku").exists())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.price").exists())
                .andExpect(jsonPath("$.errors.stockQuantity").exists());
        verifyNoInteractions(service);
    }

    @Test
    void createWithTooManyDecimalsIs400() throws Exception {
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"X\",\"name\":\"X\",\"price\":1.999,\"stockQuantity\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.price").exists());
    }

    @Test
    void duplicateSkuIs409() throws Exception {
        when(service.create(any())).thenThrow(new ConflictException("Product with SKU MOUSE-001 already exists"));
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"MOUSE-001\",\"name\":\"Dup\",\"price\":1,\"stockQuantity\":1}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Product with SKU MOUSE-001 already exists"));
    }

    @Test
    void getUnknownIs404() throws Exception {
        when(service.findById(ID)).thenThrow(NotFoundException.of("Product", ID));
        mvc.perform(get("/api/products/{id}", ID))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void updateReturns200() throws Exception {
        when(service.update(eq(ID), any(ProductRequest.class))).thenReturn(mouse());
        mvc.perform(put("/api/products/{id}", ID).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"MOUSE-001\",\"name\":\"Wireless Mouse\",\"price\":29.99,\"stockQuantity\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Wireless Mouse"));
    }
}
