package com.lirmo.multitenate.dataplane.product.application.usecases;

import com.lirmo.multitenate.dataplane.product.application.usecases.support.ProductLookupHelper;
import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.in.usecases.DeleteProductUseCase;
import com.lirmo.multitenate.dataplane.product.domain.port.out.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class DeleteProductService implements DeleteProductUseCase {

  private final ProductLookupHelper lookupHelper;
  private final ProductRepository productRepository;

  @Override
  public void deleteProduct(final String productId, final String deletedBy) {
    final Product product = this.lookupHelper.requireProduct(productId);
    this.productRepository.save(product.softDelete(deletedBy));
    log.info("Product soft-deleted - id: {}, deletedBy: {}", productId, deletedBy);
  }
}
