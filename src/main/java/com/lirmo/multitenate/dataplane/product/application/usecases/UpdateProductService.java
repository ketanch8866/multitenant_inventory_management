package com.lirmo.multitenate.dataplane.product.application.usecases;

import com.lirmo.multitenate.dataplane.category.application.usecases.support.CategoryLookupHelper;
import com.lirmo.multitenate.dataplane.product.application.usecases.support.ProductLookupHelper;
import com.lirmo.multitenate.dataplane.product.domain.exception.ProductDomainException;
import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.in.command.UpdateProductCommand;
import com.lirmo.multitenate.dataplane.product.domain.port.in.usecases.UpdateProductUseCase;
import com.lirmo.multitenate.dataplane.product.domain.port.out.ProductRepository;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
@TenantTransactional
public class UpdateProductService implements UpdateProductUseCase {

  private final ProductLookupHelper productLookupHelper;
  private final CategoryLookupHelper categoryLookupHelper;
  private final ProductRepository productRepository;

  @Override
  public Product updateProduct(final UpdateProductCommand command) {
    final Product existing = this.productLookupHelper.requireProduct(command.productId());

    if (command.expectedVersion() != null && !Objects.equals(existing.getVersion(), command.expectedVersion())) {
      throw ProductDomainException.staleVersion(command.productId());
    }

    if (!existing.getReference().equalsIgnoreCase(command.reference())
        && this.productRepository.existsByReferenceIgnoreCaseAndDeletedFalse(command.reference())) {
      throw ProductDomainException.duplicateReference(command.reference());
    }
    if (command.categoryId() != null) {
      this.categoryLookupHelper.requireCategory(command.categoryId());
    }

    final Product updated = existing.toBuilder()
        .name(command.name())
        .reference(command.reference())
        .description(command.description())
        .alertThreshold(command.alertThreshold())
        .price(command.price())
        .categoryId(command.categoryId())
        .updatedAt(Instant.now())
        .updatedBy(command.updatedBy())
        .build();

    updated.validate();
    final Product saved = this.productRepository.save(updated);
    log.info("Product updated - id: {}, updatedBy: {}", saved.getId(), command.updatedBy());
    return saved;
  }
}
