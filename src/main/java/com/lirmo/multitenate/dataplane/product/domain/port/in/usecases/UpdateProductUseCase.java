package com.lirmo.multitenate.dataplane.product.domain.port.in.usecases;

import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.in.command.UpdateProductCommand;

public interface UpdateProductUseCase {
  Product updateProduct(UpdateProductCommand command);
}
