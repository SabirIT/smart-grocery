package com.smartgrocery.repository;

import com.smartgrocery.entity.ProductBatch;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ProductBatchRepository extends JpaRepository<ProductBatch, Long> {

    boolean existsByProductIdAndLotNumberIgnoreCaseAndExpiryDate(Long productId, String lotNumber, LocalDate expiryDate);

    @Query("SELECT b FROM ProductBatch b JOIN FETCH b.product p JOIN FETCH p.category WHERE b.id = :id")
    Optional<ProductBatch> findByIdWithProduct(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM ProductBatch b JOIN FETCH b.product p JOIN FETCH p.category WHERE b.id = :id")
    Optional<ProductBatch> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT b FROM ProductBatch b JOIN FETCH b.product p JOIN FETCH p.category WHERE b.qrToken = :qrToken")
    Optional<ProductBatch> findByQrTokenWithProduct(@Param("qrToken") String qrToken);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM ProductBatch b JOIN FETCH b.product p JOIN FETCH p.category WHERE b.qrToken = :qrToken")
    Optional<ProductBatch> findByQrTokenForUpdate(@Param("qrToken") String qrToken);

    @Query("""
            SELECT b FROM ProductBatch b
            JOIN FETCH b.product p
            JOIN FETCH p.category
            WHERE b.product.id = :productId
              AND b.active = true
              AND b.availableQuantity > 0
              AND b.expiryDate > :today
            ORDER BY b.expiryDate ASC, b.id ASC
            """)
    List<ProductBatch> findEligibleFefoBatches(@Param("productId") Long productId, @Param("today") LocalDate today);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT b FROM ProductBatch b
            WHERE b.product.id = :productId
              AND b.active = true
              AND b.availableQuantity > 0
              AND b.expiryDate > :today
            ORDER BY b.expiryDate ASC, b.id ASC
            """)
    List<ProductBatch> findEligibleFefoBatchesForUpdate(@Param("productId") Long productId, @Param("today") LocalDate today);

    @Query(
            value = """
                    SELECT b FROM ProductBatch b
                    JOIN FETCH b.product p
                    JOIN FETCH p.category
                    WHERE (:productId IS NULL OR p.id = :productId)
                      AND (:active IS NULL OR b.active = :active)
                      AND (:expiringBefore IS NULL OR b.expiryDate <= :expiringBefore)
                    """,
            countQuery = """
                    SELECT COUNT(b) FROM ProductBatch b
                    WHERE (:productId IS NULL OR b.product.id = :productId)
                      AND (:active IS NULL OR b.active = :active)
                      AND (:expiringBefore IS NULL OR b.expiryDate <= :expiringBefore)
                    """
    )
    Page<ProductBatch> searchBatches(
            @Param("productId") Long productId,
            @Param("expiringBefore") LocalDate expiringBefore,
            @Param("active") Boolean active,
            Pageable pageable
    );

    List<ProductBatch> findByProductIdIn(List<Long> productIds);

    @Query("""
            SELECT b FROM ProductBatch b
            JOIN FETCH b.product p
            WHERE b.active = true
              AND b.availableQuantity > 0
            """)
    List<ProductBatch> findAllActiveWithStock();

    @Query("""
            SELECT b FROM ProductBatch b
            JOIN FETCH b.product p
            JOIN FETCH p.category
            WHERE b.active = true
              AND b.availableQuantity > 0
              AND b.expiryDate > :today
              AND b.expiryDate <= :cutoffDate
            ORDER BY b.expiryDate ASC, b.id ASC
            """)
    List<ProductBatch> findNearExpiryBatches(
            @Param("today") LocalDate today,
            @Param("cutoffDate") LocalDate cutoffDate
    );

    @Query("""
            SELECT b FROM ProductBatch b
            JOIN FETCH b.product p
            JOIN FETCH p.category
            WHERE b.availableQuantity > 0
              AND b.expiryDate <= :today
            ORDER BY b.expiryDate ASC, b.id ASC
            """)
    List<ProductBatch> findExpiredBatchesWithStock(@Param("today") LocalDate today);
}
