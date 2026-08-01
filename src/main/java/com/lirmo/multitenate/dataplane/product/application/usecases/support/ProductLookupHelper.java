package com.lirmo.multitenate.dataplane.product.application.usecases.support;

import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.out.ProductRepository;
import com.lirmo.multitenate.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProductLookupHelper {

  private final ProductRepository productRepository;

  public Product requireProduct(final String productId) {
    return this.productRepository.findByIdAndDeletedFalse(productId)
        .orElseThrow(() -> new ResourceNotFoundException("Product not found with id " + productId));
  }
}
