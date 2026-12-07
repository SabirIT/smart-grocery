package com.smartgrocery.repository;

import com.smartgrocery.entity.StockMovement;
import com.smartgrocery.enums.StockMovementType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    long countByProductBatchId(Long productBatchId);

    @Query(
            value = """
                    SELECT sm FROM StockMovement sm
                    JOIN FETCH sm.productBatch b
                    JOIN FETCH b.product p
                    JOIN FETCH sm.performedBy u
                    WHERE (:batchId IS NULL OR b.id = :batchId)
                    ORDER BY sm.createdAt DESC, sm.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(sm) FROM StockMovement sm
                    WHERE (:batchId IS NULL OR sm.productBatch.id = :batchId)
                    """
    )
    Page<StockMovement> findLedgerEntries(@Param("batchId") Long batchId, Pageable pageable);

    @Query(
            value = """
                    SELECT sm FROM StockMovement sm
                    JOIN FETCH sm.productBatch b
                    JOIN FETCH b.product p
                    JOIN FETCH sm.performedBy u
                    WHERE (:batchId IS NULL OR b.id = :batchId)
                      AND (:productId IS NULL OR p.id = :productId)
                      AND (:movementType IS NULL OR sm.movementType = :movementType)
                      AND (:fromInstant IS NULL OR sm.createdAt >= :fromInstant)
                      AND (:toInstant IS NULL OR sm.createdAt <= :toInstant)
                    ORDER BY sm.createdAt DESC, sm.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(sm) FROM StockMovement sm
                    WHERE (:batchId IS NULL OR sm.productBatch.id = :batchId)
                      AND (:productId IS NULL OR sm.productBatch.product.id = :productId)
                      AND (:movementType IS NULL OR sm.movementType = :movementType)
                      AND (:fromInstant IS NULL OR sm.createdAt >= :fromInstant)
                      AND (:toInstant IS NULL OR sm.createdAt <= :toInstant)
                    """
    )
    Page<StockMovement> searchMovements(
            @Param("batchId") Long batchId,
            @Param("productId") Long productId,
            @Param("movementType") StockMovementType movementType,
            @Param("fromInstant") Instant fromInstant,
            @Param("toInstant") Instant toInstant,
            Pageable pageable
    );
}
