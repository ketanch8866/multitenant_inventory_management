package com.lirmo.multitenate.dataplane.category.web.controller;

import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.dataplane.category.domain.port.in.usecases.CreateCategoryUseCase;
import com.lirmo.multitenate.dataplane.category.domain.port.in.usecases.DeleteCategoryUseCase;
import com.lirmo.multitenate.dataplane.category.domain.port.in.usecases.GetCategoryUseCase;
import com.lirmo.multitenate.dataplane.category.domain.port.in.usecases.ListCategoriesUseCase;
import com.lirmo.multitenate.dataplane.category.domain.port.in.usecases.UpdateCategoryUseCase;
import com.lirmo.multitenate.dataplane.category.web.dto.CategoryResponse;
import com.lirmo.multitenate.dataplane.category.web.dto.CreateCategoryRequest;
import com.lirmo.multitenate.dataplane.category.web.dto.UpdateCategoryRequest;
import com.lirmo.multitenate.dataplane.category.web.mapper.CategoryWebMapper;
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
@RequestMapping("/api/v1/categories")
public class CategoryController {

  private final CreateCategoryUseCase createCategoryUseCase;
  private final UpdateCategoryUseCase updateCategoryUseCase;
  private final GetCategoryUseCase getCategoryUseCase;
  private final ListCategoriesUseCase listCategoriesUseCase;
  private final DeleteCategoryUseCase deleteCategoryUseCase;
  private final CategoryWebMapper mapper;

  @PostMapping
  @PreAuthorize("hasAnyAuthority('ROLE_COMPANY_ADMIN', 'ROLE_ADMINISTRATOR')")
  public ResponseEntity<CategoryResponse> create(@Valid @RequestBody final CreateCategoryRequest request,
                                                 final Authentication authentication) {
    final Category created = this.createCategoryUseCase.createCategory(
        this.mapper.toCommand(request, authentication.getName()));
    final CategoryResponse response = this.mapper.toResponse(created);
    return ResponseEntity.created(URI.create("/api/v1/categories/" + created.getId())).body(response);
  }

  @GetMapping
  public ResponseEntity<PageResult<CategoryResponse>> findAll(
      @RequestParam(defaultValue = "0") final int page,
      @RequestParam(defaultValue = "20") final int size) {

    final PageResult<Category> result = this.listCategoriesUseCase.listCategories(page, size);
    final List<CategoryResponse> content = result.content().stream().map(this.mapper::toResponse).toList();
    return ResponseEntity.ok(new PageResult<>(content, result.page(), result.size(), result.totalElements(), result.totalPages()));
  }

  @GetMapping("/{categoryId}")
  public ResponseEntity<CategoryResponse> findById(@PathVariable final String categoryId) {
    return ResponseEntity.ok(this.mapper.toResponse(this.getCategoryUseCase.getCategory(categoryId)));
  }

  @PutMapping("/{categoryId}")
  @PreAuthorize("hasAnyAuthority('ROLE_COMPANY_ADMIN', 'ROLE_ADMINISTRATOR')")
  public ResponseEntity<CategoryResponse> update(@PathVariable final String categoryId,
                                                 @Valid @RequestBody final UpdateCategoryRequest request,
                                                 final Authentication authentication) {
    final Category updated = this.updateCategoryUseCase.updateCategory(
        this.mapper.toCommand(request, categoryId, authentication.getName()));
    return ResponseEntity.ok(this.mapper.toResponse(updated));
  }

  @DeleteMapping("/{categoryId}")
  @PreAuthorize("hasAnyAuthority('ROLE_COMPANY_ADMIN', 'ROLE_ADMINISTRATOR')")
  public ResponseEntity<Void> delete(@PathVariable final String categoryId, final Authentication authentication) {
    this.deleteCategoryUseCase.deleteCategory(categoryId, authentication.getName());
    return ResponseEntity.noContent().build();
  }
}
