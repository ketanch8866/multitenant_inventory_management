package com.lirmo.multitenate.dataplane.category.web.mapper;

import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.dataplane.category.domain.port.in.command.CreateCategoryCommand;
import com.lirmo.multitenate.dataplane.category.domain.port.in.command.UpdateCategoryCommand;
import com.lirmo.multitenate.dataplane.category.web.dto.CategoryResponse;
import com.lirmo.multitenate.dataplane.category.web.dto.CreateCategoryRequest;
import com.lirmo.multitenate.dataplane.category.web.dto.UpdateCategoryRequest;
import org.springframework.stereotype.Component;

@Component
public class CategoryWebMapper {

  public CreateCategoryCommand toCommand(final CreateCategoryRequest request, final String createdBy) {
    return new CreateCategoryCommand(request.name(), request.description(), createdBy);
  }

  public UpdateCategoryCommand toCommand(final UpdateCategoryRequest request, final String categoryId, final String updatedBy) {
    return new UpdateCategoryCommand(categoryId, request.name(), request.description(), request.expectedVersion(), updatedBy);
  }

  public CategoryResponse toResponse(final Category category) {
    return new CategoryResponse(
        category.getId(),
        category.getName(),
        category.getDescription(),
        category.getVersion(),
        category.getCreatedAt(),
        category.getUpdatedAt()
    );
  }
}
