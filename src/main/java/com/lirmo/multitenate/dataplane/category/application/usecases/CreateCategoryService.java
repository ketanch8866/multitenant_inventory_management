package com.lirmo.multitenate.dataplane.category.application.usecases;

import com.lirmo.multitenate.dataplane.category.domain.exception.CategoryDomainException;
import com.lirmo.multitenate.dataplane.category.domain.model.Category;
import com.lirmo.multitenate.dataplane.category.domain.port.in.command.CreateCategoryCommand;
import com.lirmo.multitenate.dataplane.category.domain.port.in.usecases.CreateCategoryUseCase;
import com.lirmo.multitenate.dataplane.category.domain.port.out.CategoryRepository;
import com.lirmo.multitenate.shared.transaction.TenantTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
@TenantTransactional
public class CreateCategoryService implements CreateCategoryUseCase {

  private final CategoryRepository categoryRepository;

  @Override
  public Category createCategory(final CreateCategoryCommand command) {
    if (this.categoryRepository.existsByNameIgnoreCaseAndDeletedFalse(command.name())) {
      throw CategoryDomainException.duplicateName(command.name());
    }

    final Category category = Category.builder()
        .name(command.name())
        .description(command.description())
        .createdAt(Instant.now())
        .createdBy(command.createdBy())
        .deleted(false)
        .build();

    category.validate();
    final Category saved = this.categoryRepository.save(category);
    log.info("Category created - id: {}, name: {}, createdBy: {}", saved.getId(), saved.getName(), command.createdBy());
    return saved;
  }
}
