package com.lirmo.multitenate.dataplane.product.application.usecases;

import com.lirmo.multitenate.dataplane.category.application.usecases.support.CategoryLookupHelper;
import com.lirmo.multitenate.dataplane.product.domain.exception.ProductDomainException;
import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.in.command.CreateProductCommand;
import com.lirmo.multitenate.dataplane.product.domain.port.in.usecases.CreateProductUseCase;
import com.lirmo.multitenate.dataplane.product.domain.port.out.ProductRepository;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
@TenantTransactional
public class CreateProductService implements CreateProductUseCase {

  private final ProductRepository productRepository;
  private final CategoryLookupHelper categoryLookupHelper;

  @Override
  public Product createProduct(final CreateProductCommand command) {
    if (this.productRepository.existsByReferenceIgnoreCaseAndDeletedFalse(command.reference())) {
      throw ProductDomainException.duplicateReference(command.reference());
    }
    if (command.categoryId() != null) {
      this.categoryLookupHelper.requireCategory(command.categoryId());   // throws ResourceNotFoundException if missing
    }

    final Product product = Product.builder()
        .name(command.name())
        .reference(command.reference())
        .description(command.description())
        .alertThreshold(command.alertThreshold())
        .price(command.price())
        .categoryId(command.categoryId())
        .createdAt(Instant.now())
        .createdBy(command.createdBy())
        .deleted(false)
        .build();

    product.validate();
    final Product saved = this.productRepository.save(product);
    log.info("Product created - id: {}, reference: {}, createdBy: {}", saved.getId(), saved.getReference(), command.createdBy());
    return saved;
  }
}
