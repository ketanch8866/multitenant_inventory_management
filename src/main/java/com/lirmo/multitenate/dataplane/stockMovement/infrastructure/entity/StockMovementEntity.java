package com.lirmo.multitenate.dataplane.stockMovement.infrastructure.entity;

import com.lirmo.multitenate.dataplane.product.infrastructure.entity.ProductEntity;
import com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType;
import com.lirmo.multitenate.shared.entities.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.LocalDate;

@Entity
@Table(name = "stock_movements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class StockMovementEntity extends TenantScopedEntity {

  @Enumerated(EnumType.STRING)
  @Column(name = "type_mvt", nullable = false, length = 30)
  private StockMovementType typeMvt;

  @Column(name = "quantity", nullable = false)
  private Integer quantity;

  @Column(name = "date_mvt", nullable = false)
  private LocalDate dateMvt;

  @Column(name = "comment", columnDefinition = "TEXT")
  private String comment;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "product_id", nullable = false)
  private ProductEntity product;
}
