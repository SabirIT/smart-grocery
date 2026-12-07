package com.smartgrocery.repository;

import com.smartgrocery.entity.Payment;
import com.smartgrocery.enums.PartyType;
import com.smartgrocery.enums.PaymentDirection;
import com.smartgrocery.enums.PaymentMethod;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @Query("""
            SELECT p FROM Payment p
            LEFT JOIN FETCH p.customer c
            LEFT JOIN FETCH p.supplier s
            JOIN FETCH p.recordedBy u
            WHERE p.id IN :ids
            """)
    List<Payment> findAllWithDetailsByIdIn(@Param("ids") List<Long> ids);

    @Query("""
            SELECT p FROM Payment p
            LEFT JOIN FETCH p.customer c
            JOIN FETCH p.recordedBy u
            WHERE p.customer.id = :customerId
            ORDER BY p.paymentDate DESC, p.id DESC
            """)
    List<Payment> findCustomerPayments(@Param("customerId") Long customerId);

    @Query("""
            SELECT COALESCE(SUM(
                CASE WHEN p.direction = com.smartgrocery.enums.PaymentDirection.INBOUND
                     THEN p.amount
                     ELSE -p.amount
                END
            ), 0)
            FROM Payment p
            WHERE p.customer.id = :customerId
            """)
    BigDecimal sumNetPaidByCustomerId(@Param("customerId") Long customerId);

    @Query("""
            SELECT COALESCE(SUM(
                CASE WHEN p.direction = com.smartgrocery.enums.PaymentDirection.OUTBOUND
                     THEN p.amount
                     ELSE -p.amount
                END
            ), 0)
            FROM Payment p
            WHERE p.supplier.id = :supplierId
            """)
    BigDecimal sumNetPaidBySupplierId(@Param("supplierId") Long supplierId);

    @Query(
            value = """
                    SELECT p FROM Payment p
                    LEFT JOIN FETCH p.customer c
                    LEFT JOIN FETCH p.supplier s
                    JOIN FETCH p.recordedBy u
                    WHERE (:partyType IS NULL OR p.partyType = :partyType)
                      AND (:direction IS NULL OR p.direction = :direction)
                      AND (:customerId IS NULL OR c.id = :customerId)
                      AND (:supplierId IS NULL OR s.id = :supplierId)
                      AND (:paymentMethod IS NULL OR p.paymentMethod = :paymentMethod)
                      AND (:fromInstant IS NULL OR p.paymentDate >= :fromInstant)
                      AND (:toInstant IS NULL OR p.paymentDate <= :toInstant)
                    """,
            countQuery = """
                    SELECT COUNT(p) FROM Payment p
                    LEFT JOIN p.customer c
                    LEFT JOIN p.supplier s
                    WHERE (:partyType IS NULL OR p.partyType = :partyType)
                      AND (:direction IS NULL OR p.direction = :direction)
                      AND (:customerId IS NULL OR c.id = :customerId)
                      AND (:supplierId IS NULL OR s.id = :supplierId)
                      AND (:paymentMethod IS NULL OR p.paymentMethod = :paymentMethod)
                      AND (:fromInstant IS NULL OR p.paymentDate >= :fromInstant)
                      AND (:toInstant IS NULL OR p.paymentDate <= :toInstant)
                    """
    )
    Page<Payment> searchPayments(
            @Param("partyType") PartyType partyType,
            @Param("direction") PaymentDirection direction,
            @Param("customerId") Long customerId,
            @Param("supplierId") Long supplierId,
            @Param("paymentMethod") PaymentMethod paymentMethod,
            @Param("fromInstant") Instant fromInstant,
            @Param("toInstant") Instant toInstant,
            Pageable pageable
    );
}
