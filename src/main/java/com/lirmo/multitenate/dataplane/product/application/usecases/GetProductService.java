package com.lirmo.multitenate.dataplane.product.application.usecases;

import com.lirmo.multitenate.dataplane.product.application.usecases.support.ProductLookupHelper;
import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.in.usecases.GetProductUseCase;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@TenantTransactional(readOnly = true)
public class GetProductService implements GetProductUseCase {

  private final ProductLookupHelper lookupHelper;

  @Override
  public Product getProduct(final String productId) {
    return this.lookupHelper.requireProduct(productId);
  }
}
