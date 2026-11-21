package com.lirmo.multitenate.dataplane.category.application.usecases;

import com.lirmo.multitenate.dataplane.category.application.usecases.support.CategoryLookupHelper;
import com.lirmo.multitenate.dataplane.category.domain.exception.CategoryDomainException;
import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.dataplane.category.domain.port.in.command.UpdateCategoryCommand;
import com.lirmo.multitenate.dataplane.category.domain.port.in.usecases.UpdateCategoryUseCase;
import com.lirmo.multitenate.dataplane.category.domain.port.out.CategoryRepository;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
@TenantTransactional
public class UpdateCategoryService implements UpdateCategoryUseCase {

  private final CategoryLookupHelper lookupHelper;
  private final CategoryRepository categoryRepository;

  @Override
  public Category updateCategory(final UpdateCategoryCommand command) {

    final Category existing = this.lookupHelper.requireCategory(command.categoryId());

    if (command.expectedVersion() != null && !Objects.equals(existing.getVersion(), command.expectedVersion())) {
      throw CategoryDomainException.staleVersion(command.categoryId());
    }

    if (!existing.getName().equalsIgnoreCase(command.name())
        && this.categoryRepository.existsByNameIgnoreCaseAndDeletedFalse(command.name())) {
      throw CategoryDomainException.duplicateName(command.name());
    }

    final Category updated = existing.toBuilder()
        .name(command.name())
        .description(command.description())
        .updatedAt(Instant.now())
        .updatedBy(command.updatedBy())
        .build();

    updated.validate();
    final Category saved = this.categoryRepository.save(updated);
    log.info("Category updated - id: {}, updatedBy: {}", saved.getId(), command.updatedBy());
    return saved;
  }
}
