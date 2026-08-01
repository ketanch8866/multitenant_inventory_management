package com.lirmo.multitenate.dataplane.product.domain.port.in.usecases;

public interface DeleteProductUseCase {
  void deleteProduct(String productId, String deletedBy);
}
