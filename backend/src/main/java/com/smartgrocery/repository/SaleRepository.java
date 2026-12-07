package com.smartgrocery.repository;

import com.smartgrocery.entity.Sale;
import com.smartgrocery.enums.SaleStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SaleRepository extends JpaRepository<Sale, Long> {

    List<Sale> findByCustomerIdOrderBySaleDateAscIdAsc(Long customerId);

    @Query("""
            SELECT DISTINCT s FROM Sale s
            LEFT JOIN FETCH s.customer c
            JOIN FETCH s.cashier u
            LEFT JOIN FETCH s.items i
            LEFT JOIN FETCH i.productBatch b
            LEFT JOIN FETCH b.product p
            WHERE s.saleDate >= :fromInstant
              AND s.saleDate <= :toInstant
            ORDER BY s.saleDate ASC, s.id ASC
            """)
    List<Sale> findSalesWithItemsBetween(
            @Param("fromInstant") Instant fromInstant,
            @Param("toInstant") Instant toInstant
    );

    @Query("""
            SELECT DISTINCT s FROM Sale s
            LEFT JOIN FETCH s.customer c
            JOIN FETCH s.cashier u
            LEFT JOIN FETCH s.items i
            LEFT JOIN FETCH i.productBatch b
            LEFT JOIN FETCH b.product p
            WHERE s.id = :id
            """)
    Optional<Sale> findByIdWithDetails(@Param("id") Long id);

    @Query("""
            SELECT DISTINCT s FROM Sale s
            LEFT JOIN FETCH s.customer c
            JOIN FETCH s.cashier u
            LEFT JOIN FETCH s.items i
            LEFT JOIN FETCH i.productBatch b
            LEFT JOIN FETCH b.product p
            WHERE LOWER(s.invoiceNumber) = LOWER(:invoiceNumber)
            """)
    Optional<Sale> findByInvoiceNumberWithDetails(@Param("invoiceNumber") String invoiceNumber);

    @Query("""
            SELECT DISTINCT s FROM Sale s
            LEFT JOIN FETCH s.customer c
            JOIN FETCH s.cashier u
            LEFT JOIN FETCH s.items i
            LEFT JOIN FETCH i.productBatch b
            LEFT JOIN FETCH b.product p
            WHERE s.idempotencyKey = :idempotencyKey
            """)
    Optional<Sale> findByIdempotencyKeyWithDetails(@Param("idempotencyKey") String idempotencyKey);

    @Query("""
            SELECT DISTINCT s FROM Sale s
            LEFT JOIN FETCH s.customer c
            JOIN FETCH s.cashier u
            LEFT JOIN FETCH s.items i
            LEFT JOIN FETCH i.productBatch b
            LEFT JOIN FETCH b.product p
            WHERE s.id IN :ids
            """)
    List<Sale> findAllWithDetailsByIdIn(@Param("ids") List<Long> ids);

    @Query(
            value = """
                    SELECT s FROM Sale s
                    LEFT JOIN FETCH s.customer c
                    JOIN FETCH s.cashier u
                    WHERE (:customerId IS NULL OR c.id = :customerId)
                      AND (:cashierId IS NULL OR u.id = :cashierId)
                      AND (:status IS NULL OR s.saleStatus = :status)
                      AND (:fromInstant IS NULL OR s.saleDate >= :fromInstant)
                      AND (:toInstant IS NULL OR s.saleDate <= :toInstant)
                      AND (:search IS NULL
                           OR LOWER(s.invoiceNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR LOWER(COALESCE(c.name, '')) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR COALESCE(c.phone, '') LIKE CONCAT('%', :search, '%'))
                    """,
            countQuery = """
                    SELECT COUNT(s) FROM Sale s
                    LEFT JOIN s.customer c
                    WHERE (:customerId IS NULL OR c.id = :customerId)
                      AND (:cashierId IS NULL OR s.cashier.id = :cashierId)
                      AND (:status IS NULL OR s.saleStatus = :status)
                      AND (:fromInstant IS NULL OR s.saleDate >= :fromInstant)
                      AND (:toInstant IS NULL OR s.saleDate <= :toInstant)
                      AND (:search IS NULL
                           OR LOWER(s.invoiceNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR LOWER(COALESCE(c.name, '')) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR COALESCE(c.phone, '') LIKE CONCAT('%', :search, '%'))
                    """
    )
    Page<Sale> searchSales(
            @Param("customerId") Long customerId,
            @Param("cashierId") Long cashierId,
            @Param("status") SaleStatus status,
            @Param("fromInstant") Instant fromInstant,
            @Param("toInstant") Instant toInstant,
            @Param("search") String search,
            Pageable pageable
    );
}
