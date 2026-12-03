package com.oms.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.oms.TestFixtures;
import com.oms.common.ConflictException;
import com.oms.common.NotFoundException;
import com.oms.customer.CustomerDtos.CreateCustomerRequest;
import com.oms.customer.CustomerDtos.CustomerResponse;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    CustomerRepository repository;

    @InjectMocks
    CustomerService service;

    @Test
    void createNormalisesEmailAndTrimsName() {
        when(repository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        when(repository.saveAndFlush(any(Customer.class))).thenAnswer(inv -> {
            Customer c = inv.getArgument(0);
            TestFixtures.assignId(c, UUID.randomUUID());
            return c;
        });

        CustomerResponse res = service.create(new CreateCustomerRequest("  New Person ", " New@Example.COM "));

        ArgumentCaptor<Customer> saved = ArgumentCaptor.forClass(Customer.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("new@example.com");
        assertThat(saved.getValue().getName()).isEqualTo("New Person");
        assertThat(res.id()).isNotNull();
    }

    @Test
    void duplicateEmailIsConflict() {
        when(repository.existsByEmailIgnoreCase("ada@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CreateCustomerRequest("Ada", "ADA@example.com")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("ada@example.com");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void findByIdAndNotFound() {
        when(repository.findById(TestFixtures.CUSTOMER_ID)).thenReturn(Optional.of(TestFixtures.ada()));
        assertThat(service.findById(TestFixtures.CUSTOMER_ID).name()).isEqualTo("Ada Lovelace");

        UUID unknown = UUID.randomUUID();
        when(repository.findById(unknown)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getEntity(unknown))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining(unknown.toString());
    }
}
