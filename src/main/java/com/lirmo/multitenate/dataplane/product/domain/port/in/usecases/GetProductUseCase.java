package com.lirmo.multitenate.dataplane.product.domain.port.in.usecases;

import com.lirmo.multitenate.dataplane.product.domain.model.Product;

public interface GetProductUseCase {
  Product getProduct(String productId);
}
