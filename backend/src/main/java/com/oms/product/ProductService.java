package com.oms.product;

import com.oms.common.ConflictException;
import com.oms.common.NotFoundException;
import com.oms.product.ProductDtos.ProductRequest;
import com.oms.product.ProductDtos.ProductResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProductService {

    private final ProductRepository repository;

    public ProductService(ProductRepository repository) {
        this.repository = repository;
    }

    public List<ProductResponse> findAll() {
        return repository.findAll(Sort.by("name")).stream().map(ProductResponse::from).toList();
    }

    public ProductResponse findById(UUID id) {
        return ProductResponse.from(getEntity(id));
    }

    private Product getEntity(UUID id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Product", id));
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        String sku = request.sku().trim();
        if (repository.existsBySku(sku)) {
            throw new ConflictException("Product with SKU " + sku + " already exists");
        }
        Product saved = repository.saveAndFlush(
                new Product(sku, request.name().trim(), request.price(), request.stockQuantity()));
        return ProductResponse.from(saved);
    }

    @Transactional
    public ProductResponse update(UUID id, ProductRequest request) {
        Product product = getEntity(id);
        String sku = request.sku().trim();
        if (repository.existsBySkuAndIdNot(sku, id)) {
            throw new ConflictException("Product with SKU " + sku + " already exists");
        }
        product.update(sku, request.name().trim(), request.price(), request.stockQuantity());
        return ProductResponse.from(repository.saveAndFlush(product));
    }
}
