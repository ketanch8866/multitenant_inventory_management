package com.lirmo.multitenate.dataplane.product.domain.port.in.usecases;

import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.in.command.CreateProductCommand;

public interface CreateProductUseCase {
  Product createProduct(CreateProductCommand command);
}
