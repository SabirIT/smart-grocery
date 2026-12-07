package com.smartgrocery.repository;

import com.smartgrocery.entity.ProductReturn;
import com.smartgrocery.enums.ReturnStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ProductReturnRepository extends JpaRepository<ProductReturn, Long> {

    @Query("""
            SELECT DISTINCT pr FROM ProductReturn pr
            JOIN FETCH pr.sale s
            LEFT JOIN FETCH s.customer c
            JOIN FETCH pr.processedBy u
            LEFT JOIN FETCH pr.items ri
            LEFT JOIN FETCH ri.saleItem si
            LEFT JOIN FETCH si.productBatch b
            LEFT JOIN FETCH b.product p
            WHERE pr.id = :id
            """)
    Optional<ProductReturn> findByIdWithDetails(@Param("id") Long id);

    @Query("""
            SELECT DISTINCT pr FROM ProductReturn pr
            JOIN FETCH pr.sale s
            LEFT JOIN FETCH s.customer c
            JOIN FETCH pr.processedBy u
            LEFT JOIN FETCH pr.items ri
            LEFT JOIN FETCH ri.saleItem si
            LEFT JOIN FETCH si.productBatch b
            LEFT JOIN FETCH b.product p
            WHERE pr.id IN :ids
            """)
    List<ProductReturn> findAllWithDetailsByIdIn(@Param("ids") List<Long> ids);

    @Query(
            value = """
                    SELECT pr FROM ProductReturn pr
                    JOIN FETCH pr.sale s
                    LEFT JOIN FETCH s.customer c
                    JOIN FETCH pr.processedBy u
                    WHERE (:saleId IS NULL OR s.id = :saleId)
                      AND (:customerId IS NULL OR c.id = :customerId)
                      AND (:status IS NULL OR pr.status = :status)
                      AND (:fromInstant IS NULL OR pr.returnDate >= :fromInstant)
                      AND (:toInstant IS NULL OR pr.returnDate <= :toInstant)
                      AND (:search IS NULL
                           OR LOWER(pr.returnNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR LOWER(s.invoiceNumber) LIKE LOWER(CONCAT('%', :search, '%')))
                    """,
            countQuery = """
                    SELECT COUNT(pr) FROM ProductReturn pr
                    LEFT JOIN pr.sale.customer c
                    WHERE (:saleId IS NULL OR pr.sale.id = :saleId)
                      AND (:customerId IS NULL OR c.id = :customerId)
                      AND (:status IS NULL OR pr.status = :status)
                      AND (:fromInstant IS NULL OR pr.returnDate >= :fromInstant)
                      AND (:toInstant IS NULL OR pr.returnDate <= :toInstant)
                      AND (:search IS NULL
                           OR LOWER(pr.returnNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR LOWER(pr.sale.invoiceNumber) LIKE LOWER(CONCAT('%', :search, '%')))
                    """
    )
    Page<ProductReturn> searchReturns(
            @Param("saleId") Long saleId,
            @Param("customerId") Long customerId,
            @Param("status") ReturnStatus status,
            @Param("fromInstant") Instant fromInstant,
            @Param("toInstant") Instant toInstant,
            @Param("search") String search,
            Pageable pageable
    );

    @Query("SELECT COALESCE(SUM(pr.totalRefundAmount), 0) FROM ProductReturn pr WHERE pr.sale.id = :saleId AND pr.status = 'COMPLETED'")
    BigDecimal sumCompletedRefundBySaleId(@Param("saleId") Long saleId);

    @Query("""
            SELECT COALESCE(SUM(pr.totalRefundAmount), 0)
            FROM ProductReturn pr
            WHERE pr.sale.customer.id = :customerId
              AND pr.status = 'COMPLETED'
            """)
    BigDecimal sumCompletedRefundByCustomerId(@Param("customerId") Long customerId);

    @Query("""
            SELECT pr.sale.id, COALESCE(SUM(pr.totalRefundAmount), 0)
            FROM ProductReturn pr
            WHERE pr.sale.id IN :saleIds
              AND pr.status = 'COMPLETED'
            GROUP BY pr.sale.id
            """)
    List<Object[]> sumCompletedRefundBySaleIds(@Param("saleIds") List<Long> saleIds);

    @Query("""
            SELECT DISTINCT pr FROM ProductReturn pr
            JOIN FETCH pr.sale s
            LEFT JOIN FETCH pr.items ri
            LEFT JOIN FETCH ri.saleItem si
            WHERE pr.status = 'COMPLETED'
              AND pr.returnDate >= :fromInstant
              AND pr.returnDate <= :toInstant
            """)
    List<ProductReturn> findCompletedReturnsBetween(
            @Param("fromInstant") Instant fromInstant,
            @Param("toInstant") Instant toInstant
    );
}
