package com.oms.customer;

import com.oms.common.ConflictException;
import com.oms.common.NotFoundException;
import com.oms.customer.CustomerDtos.CreateCustomerRequest;
import com.oms.customer.CustomerDtos.CustomerResponse;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CustomerService {

    private final CustomerRepository repository;

    public CustomerService(CustomerRepository repository) {
        this.repository = repository;
    }

    public List<CustomerResponse> findAll() {
        return repository.findAll(Sort.by("name")).stream().map(CustomerResponse::from).toList();
    }

    public CustomerResponse findById(UUID id) {
        return CustomerResponse.from(getEntity(id));
    }

    public Customer getEntity(UUID id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Customer", id));
    }

    @Transactional
    public CustomerResponse create(CreateCustomerRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (repository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Customer with email " + email + " already exists");
        }
        Customer saved = repository.saveAndFlush(new Customer(request.name().trim(), email));
        return CustomerResponse.from(saved);
    }
}
