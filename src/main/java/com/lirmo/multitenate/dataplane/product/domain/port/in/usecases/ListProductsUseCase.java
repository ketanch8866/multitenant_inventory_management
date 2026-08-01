package com.lirmo.multitenate.dataplane.product.domain.port.in.usecases;

import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.shared.models.PageResult;

public interface ListProductsUseCase {
  PageResult<Product> listProducts(int page, int size);
}
