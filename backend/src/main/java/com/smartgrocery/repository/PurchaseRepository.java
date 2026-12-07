package com.smartgrocery.repository;

import com.smartgrocery.entity.Purchase;
import com.smartgrocery.enums.PurchaseStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {

    List<Purchase> findBySupplierIdAndStatusOrderByPurchaseDateAscIdAsc(Long supplierId, PurchaseStatus status);

    @Query("""
            SELECT p FROM Purchase p
            JOIN FETCH p.supplier s
            JOIN FETCH p.createdBy u
            WHERE p.purchaseDate >= :fromDate
              AND p.purchaseDate <= :toDate
            ORDER BY p.purchaseDate DESC, p.id DESC
            """)
    List<Purchase> findPurchasesBetween(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );

    @Query("""
            SELECT DISTINCT p FROM Purchase p
            JOIN FETCH p.supplier s
            JOIN FETCH p.createdBy u
            LEFT JOIN FETCH p.items i
            LEFT JOIN FETCH i.productBatch b
            LEFT JOIN FETCH b.product pr
            WHERE p.id = :id
            """)
    Optional<Purchase> findByIdWithDetails(@Param("id") Long id);

    @Query("""
            SELECT DISTINCT p FROM Purchase p
            JOIN FETCH p.supplier s
            JOIN FETCH p.createdBy u
            LEFT JOIN FETCH p.items i
            LEFT JOIN FETCH i.productBatch b
            LEFT JOIN FETCH b.product pr
            WHERE p.id IN :ids
            """)
    List<Purchase> findAllWithDetailsByIdIn(@Param("ids") List<Long> ids);

    @Query(
            value = """
                    SELECT p FROM Purchase p
                    JOIN FETCH p.supplier s
                    JOIN FETCH p.createdBy u
                    WHERE (:supplierId IS NULL OR s.id = :supplierId)
                      AND (:status IS NULL OR p.status = :status)
                      AND (:fromDate IS NULL OR p.purchaseDate >= :fromDate)
                      AND (:toDate IS NULL OR p.purchaseDate <= :toDate)
                      AND (:search IS NULL
                           OR LOWER(p.purchaseNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR LOWER(COALESCE(p.supplierInvoiceNo, '')) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR LOWER(s.name) LIKE LOWER(CONCAT('%', :search, '%')))
                    """,
            countQuery = """
                    SELECT COUNT(p) FROM Purchase p
                    WHERE (:supplierId IS NULL OR p.supplier.id = :supplierId)
                      AND (:status IS NULL OR p.status = :status)
                      AND (:fromDate IS NULL OR p.purchaseDate >= :fromDate)
                      AND (:toDate IS NULL OR p.purchaseDate <= :toDate)
                      AND (:search IS NULL
                           OR LOWER(p.purchaseNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR LOWER(COALESCE(p.supplierInvoiceNo, '')) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR LOWER(p.supplier.name) LIKE LOWER(CONCAT('%', :search, '%')))
                    """
    )
    Page<Purchase> searchPurchases(
            @Param("supplierId") Long supplierId,
            @Param("status") PurchaseStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("search") String search,
            Pageable pageable
    );
}
