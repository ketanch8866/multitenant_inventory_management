package com.lirmo.multitenate.dataplane.product.domain.port.out;

import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.shared.models.PageResult;

import java.util.Optional;

public interface ProductRepository {

  Product save(Product product);

  Optional<Product> findByIdAndDeletedFalse(String id);

  Optional<Product> findByIdForUpdate(String id);

  PageResult<Product> findAllByDeletedFalse(int page, int size);

  boolean existsByReferenceIgnoreCaseAndDeletedFalse(String reference);
}
