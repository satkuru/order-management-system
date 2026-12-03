package com.oms.customer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.oms.common.ConflictException;
import com.oms.common.NotFoundException;
import com.oms.customer.CustomerDtos.CreateCustomerRequest;
import com.oms.customer.CustomerDtos.CustomerResponse;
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

@WebMvcTest(CustomerController.class)
@Import(WebSliceTestConfig.class)
class CustomerControllerTest {

    private static final UUID ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CustomerService service;

    private static CustomerResponse ada() {
        return new CustomerResponse(ID, "Ada Lovelace", "ada@example.com", Instant.parse("2026-12-03T10:00:00Z"));
    }

    @Test
    void listReturnsCustomers() throws Exception {
        when(service.findAll()).thenReturn(List.of(ada()));
        mvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("ada@example.com"));
    }

    @Test
    void createReturns201WithLocation() throws Exception {
        when(service.create(any(CreateCustomerRequest.class))).thenReturn(ada());
        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ada Lovelace\",\"email\":\"ada@example.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/customers/" + ID))
                .andExpect(jsonPath("$.id").value(ID.toString()))
                .andExpect(jsonPath("$.createdAt").value("2026-12-03T10:00:00Z"));
    }

    @Test
    void invalidEmailAndBlankNameAre400WithErrors() throws Exception {
        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.email").exists());
        verifyNoInteractions(service);
    }

    @Test
    void duplicateEmailIs409() throws Exception {
        when(service.create(any())).thenThrow(new ConflictException("Customer with email ada@example.com already exists"));
        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ada\",\"email\":\"ada@example.com\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void unknownCustomerIs404() throws Exception {
        when(service.findById(ID)).thenThrow(NotFoundException.of("Customer", ID));
        mvc.perform(get("/api/customers/{id}", ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"));
    }

    @Test
    void dataIntegrityViolationIs409() throws Exception {
        when(service.create(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("dup"));
        mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ada\",\"email\":\"ada2@example.com\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The request violates a data constraint"));
    }
}
