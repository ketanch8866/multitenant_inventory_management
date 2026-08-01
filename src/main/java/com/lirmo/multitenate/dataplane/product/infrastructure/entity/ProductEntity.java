package com.lirmo.multitenate.dataplane.product.infrastructure.entity;

import com.lirmo.multitenate.dataplane.category.infrastructure.entity.CategoryEntity;
import com.lirmo.multitenate.dataplane.product.domain.model.Money;
import com.lirmo.multitenate.shared.entities.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

@Entity
@Table(name = "products")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class ProductEntity extends TenantScopedEntity {

  @Column(name = "name", nullable = false, length = 255)
  private String name;

  @Column(name = "reference", nullable = false, length = 255)
  private String reference;

  @Column(name = "description", columnDefinition = "TEXT")
  private String description;

  @Column(name = "alert_threshold", nullable = false)
  private Integer alertThreshold;

  @Column(name = "price", nullable = false, precision = 19, scale = 2)
  private Money price;   // MoneyConverter (autoApply) handles Money <-> NUMERIC(19,2) transparently

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "category_id")
  private CategoryEntity category;
}
