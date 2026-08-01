package com.lirmo.multitenate.dataplane.product.web.controller;

import com.lirmo.multitenate.dataplane.category.domain.port.in.usecases.GetCategoryUseCase;
import com.lirmo.multitenate.dataplane.product.domain.model.Product;
import com.lirmo.multitenate.dataplane.product.domain.port.in.usecases.CreateProductUseCase;
import com.lirmo.multitenate.dataplane.product.domain.port.in.usecases.DeleteProductUseCase;
import com.lirmo.multitenate.dataplane.product.domain.port.in.usecases.GetProductUseCase;
import com.lirmo.multitenate.dataplane.product.domain.port.in.usecases.ListProductsUseCase;
import com.lirmo.multitenate.dataplane.product.domain.port.in.usecases.UpdateProductUseCase;
import com.lirmo.multitenate.dataplane.product.web.dto.CreateProductRequest;
import com.lirmo.multitenate.dataplane.product.web.dto.ProductResponse;
import com.lirmo.multitenate.dataplane.product.web.dto.UpdateProductRequest;
import com.lirmo.multitenate.dataplane.product.web.mapper.ProductWebMapper;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases.GetAvailableQuantityUseCase;
import com.lirmo.multitenate.shared.models.PageResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/products")
public class ProductController {

  private final CreateProductUseCase createProductUseCase;
  private final UpdateProductUseCase updateProductUseCase;
  private final GetProductUseCase getProductUseCase;
  private final ListProductsUseCase listProductsUseCase;
  private final DeleteProductUseCase deleteProductUseCase;
  private final GetCategoryUseCase getCategoryUseCase;
  private final GetAvailableQuantityUseCase getAvailableQuantityUseCase;
  private final ProductWebMapper mapper;

  @PostMapping
  @PreAuthorize("hasAnyAuthority('ROLE_COMPANY_ADMIN', 'ROLE_ADMINISTRATOR')")
  public ResponseEntity<ProductResponse> create(@Valid @RequestBody final CreateProductRequest request,
      final Authentication authentication) {
    final Product created = this.createProductUseCase
        .createProduct(this.mapper.toCommand(request, authentication.getName()));
    final ProductResponse response = toResponseWithDetails(created);
    return ResponseEntity.created(URI.create("/api/v1/products/" + created.getId())).body(response);
  }

  @GetMapping
  public ResponseEntity<PageResult<ProductResponse>> findAll(
      @RequestParam(defaultValue = "0") final int page,
      @RequestParam(defaultValue = "20") final int size) {

    final PageResult<Product> result = this.listProductsUseCase.listProducts(page, size);
    final List<ProductResponse> content = result.content().stream().map(this::toResponseWithDetails).toList();
    return ResponseEntity
        .ok(new PageResult<>(content, result.page(), result.size(), result.totalElements(), result.totalPages()));
  }

  @GetMapping("/{productId}")
  public ResponseEntity<ProductResponse> findById(@PathVariable final String productId) {
    return ResponseEntity.ok(toResponseWithDetails(this.getProductUseCase.getProduct(productId)));
  }

  @PutMapping("/{productId}")
  @PreAuthorize("hasAnyAuthority('ROLE_COMPANY_ADMIN', 'ROLE_ADMINISTRATOR')")
  public ResponseEntity<ProductResponse> update(@PathVariable final String productId,
      @Valid @RequestBody final UpdateProductRequest request,
      final Authentication authentication) {
    final Product updated = this.updateProductUseCase.updateProduct(
        this.mapper.toCommand(request, productId, authentication.getName()));
    return ResponseEntity.ok(toResponseWithDetails(updated));
  }

  @DeleteMapping("/{productId}")
  @PreAuthorize("hasAnyAuthority('ROLE_COMPANY_ADMIN', 'ROLE_ADMINISTRATOR')")
  public ResponseEntity<Void> delete(@PathVariable final String productId, final Authentication authentication) {
    this.deleteProductUseCase.deleteProduct(productId, authentication.getName());
    return ResponseEntity.noContent().build();
  }


  private ProductResponse toResponseWithDetails(final Product product) {
    final String categoryName = product.getCategoryId() == null
        ? null
        : this.getCategoryUseCase.getCategory(product.getCategoryId()).getName();
    final int availableQuantity = this.getAvailableQuantityUseCase.getAvailableQuantity(product.getId());
    return this.mapper.toResponse(product, categoryName, availableQuantity);
  }
}
