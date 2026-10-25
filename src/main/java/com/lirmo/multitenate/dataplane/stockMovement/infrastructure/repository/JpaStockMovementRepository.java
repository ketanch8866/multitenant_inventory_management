package com.lirmo.multitenate.dataplane.stockMovement.infrastructure.repository;

import com.lirmo.multitenate.dataplane.stockMovement.infrastructure.entity.StockMovementEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;


@Repository
public interface JpaStockMovementRepository extends JpaRepository<StockMovementEntity, String> {

  Optional<StockMovementEntity> findByIdAndDeletedFalse(String id);

  Optional<StockMovementEntity> findByIdempotencyKey(String idempotencyKey);

  boolean existsByReversalOfMovementId(String movementId);

  Page<StockMovementEntity> findAllByProduct_IdAndDeletedFalse(String productId, Pageable pageable);

  @Query("""
      SELECT COALESCE(SUM(CASE WHEN s.typeMvt = com.lirmo.multitenate.dataplane.stockMovement.domain.model.StockMovementType.IN
                                THEN s.quantity ELSE -s.quantity END), 0)
      FROM StockMovementEntity s
      WHERE s.product.id = :productId AND s.deleted = false
      """)
  int calculateAvailableQuantity(@Param("productId") String productId);
}
