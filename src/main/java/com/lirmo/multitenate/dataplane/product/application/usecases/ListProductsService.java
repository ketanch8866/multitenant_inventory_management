package com.lirmo.multitenate.dataplane.product.application.usecases;

import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.in.usecases.ListProductsUseCase;
import com.lirmo.multitenate.dataplane.product.domain.port.out.ProductRepository;
import com.lirmo.multitenate.shared.models.PageResult;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@TenantTransactional(readOnly = true)
public class ListProductsService implements ListProductsUseCase {

  private final ProductRepository productRepository;

  @Override
  public PageResult<Product> listProducts(final int page, final int size) {
    return this.productRepository.findAllByDeletedFalse(page, size);
  }
}
