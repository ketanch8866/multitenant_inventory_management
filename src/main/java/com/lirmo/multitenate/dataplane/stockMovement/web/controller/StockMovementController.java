package com.lirmo.multitenate.dataplane.stockMovement.web.controller;

import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovement;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases.CreateStockMovementUseCase;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases.GetAvailableQuantityUseCase;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases.GetStockMovementUseCase;
import com.lirmo.multitenate.dataplane.stockMovement.domain.port.in.usecases.ListStockMovementsUseCase;
import com.lirmo.multitenate.dataplane.stockMovement.web.dto.CreateStockMovementRequest;
import com.lirmo.multitenate.dataplane.stockMovement.web.dto.StockMovementResponse;
import com.lirmo.multitenate.dataplane.stockMovement.web.mapper.StockMovementWebMapper;
import com.lirmo.multitenate.shared.models.PageResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/products/{productId}/stock-movements")
public class StockMovementController {

  private final CreateStockMovementUseCase createStockMovementUseCase;
  private final GetStockMovementUseCase getStockMovementUseCase;
  private final ListStockMovementsUseCase listStockMovementsUseCase;
  private final GetAvailableQuantityUseCase getAvailableQuantityUseCase;
  private final StockMovementWebMapper mapper;

  @PostMapping
  @PreAuthorize("hasAnyAuthority('ROLE_COMPANY_ADMIN', 'ROLE_ADMINISTRATOR', 'ROLE_SALES_OPERATOR')")
  public ResponseEntity<StockMovementResponse> create(@PathVariable final String productId,
                                                       @Valid @RequestBody final CreateStockMovementRequest request,
                                                       final Authentication authentication) {

    final StockMovement created = this.createStockMovementUseCase.createStockMovement(
        this.mapper.toCommand(request, productId, authentication.getName()));

    return ResponseEntity
        .created(URI.create("/api/v1/products/%s/stock-movements/%s".formatted(productId, created.getId())))
        .body(this.mapper.toResponse(created));
  }

  @GetMapping
  public ResponseEntity<PageResult<StockMovementResponse>> findAllForProduct(
      @PathVariable final String productId,
      @RequestParam(defaultValue = "0") final int page,
      @RequestParam(defaultValue = "20") final int size) {

    final PageResult<StockMovement> result = this.listStockMovementsUseCase.listStockMovements(productId, page, size);
    final List<StockMovementResponse> content = result.content().stream().map(this.mapper::toResponse).toList();
    return ResponseEntity.ok(new PageResult<>(content, result.page(), result.size(), result.totalElements(), result.totalPages()));
  }

  @GetMapping("/{stockMovementId}")
  public ResponseEntity<StockMovementResponse> findById(@PathVariable final String productId,
                                                        @PathVariable final String stockMovementId) {
    return ResponseEntity.ok(this.mapper.toResponse(this.getStockMovementUseCase.getStockMovement(stockMovementId)));
  }

  @GetMapping("/available-quantity")
  public ResponseEntity<Map<String, Integer>> availableQuantity(@PathVariable final String productId) {
    return ResponseEntity.ok(Map.of("availableQuantity", this.getAvailableQuantityUseCase.getAvailableQuantity(productId)));
  }

}
