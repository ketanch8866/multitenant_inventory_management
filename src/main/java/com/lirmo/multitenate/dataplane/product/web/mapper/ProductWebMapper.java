package com.lirmo.multitenate.dataplane.product.web.mapper;

import com.lirmo.multitenate.dataplane.product.domain.model.Money;
import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.in.command.CreateProductCommand;
import com.lirmo.multitenate.dataplane.product.domain.port.in.command.UpdateProductCommand;
import com.lirmo.multitenate.dataplane.product.web.dto.CreateProductRequest;
import com.lirmo.multitenate.dataplane.product.web.dto.ProductResponse;
import com.lirmo.multitenate.dataplane.product.web.dto.UpdateProductRequest;
import org.springframework.stereotype.Component;

@Component
public class ProductWebMapper {

  public CreateProductCommand toCommand(final CreateProductRequest request, final String createdBy) {
    return new CreateProductCommand(
        request.name(), request.reference(), request.description(),
        request.alertThreshold(), Money.of(request.price()), request.categoryId(), createdBy);
  }

  public UpdateProductCommand toCommand(final UpdateProductRequest request, final String productId, final String updatedBy) {
    return new UpdateProductCommand(
        productId, request.name(), request.reference(), request.description(),
        request.alertThreshold(), Money.of(request.price()), request.categoryId(),
        request.expectedVersion(), updatedBy);
  }

 public ProductResponse toResponse(final Product product, final String categoryName, final int availableQuantity) {
    return new ProductResponse(
        product.getId(), product.getName(), product.getReference(), product.getDescription(),
        product.getAlertThreshold(), product.getPrice().getValue(), product.getCategoryId(), categoryName,
        availableQuantity, product.getVersion(), product.getCreatedAt(), product.getUpdatedAt());
  }
}
