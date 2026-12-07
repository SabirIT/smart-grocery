package com.smartgrocery.repository;

import com.smartgrocery.entity.PaymentAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface PaymentAllocationRepository extends JpaRepository<PaymentAllocation, Long> {

    @Query("""
            SELECT COALESCE(SUM(
                CASE WHEN pa.payment.direction = com.smartgrocery.enums.PaymentDirection.INBOUND
                     THEN pa.allocatedAmount
                     ELSE -pa.allocatedAmount
                END
            ), 0)
            FROM PaymentAllocation pa
            WHERE pa.sale.id = :saleId
            """)
    BigDecimal sumAllocatedBySaleId(@Param("saleId") Long saleId);

    @Query("""
            SELECT pa.sale.id, COALESCE(SUM(
                CASE WHEN pa.payment.direction = com.smartgrocery.enums.PaymentDirection.INBOUND
                     THEN pa.allocatedAmount
                     ELSE -pa.allocatedAmount
                END
            ), 0)
            FROM PaymentAllocation pa
            WHERE pa.sale.id IN :saleIds
            GROUP BY pa.sale.id
            """)
    List<Object[]> sumAllocatedBySaleIds(@Param("saleIds") List<Long> saleIds);

    @Query("""
            SELECT COALESCE(SUM(
                CASE WHEN pa.payment.direction = com.smartgrocery.enums.PaymentDirection.OUTBOUND
                     THEN pa.allocatedAmount
                     ELSE -pa.allocatedAmount
                END
            ), 0)
            FROM PaymentAllocation pa
            WHERE pa.purchase.id = :purchaseId
            """)
    BigDecimal sumAllocatedByPurchaseId(@Param("purchaseId") Long purchaseId);

    @Query("""
            SELECT pa.purchase.id, COALESCE(SUM(
                CASE WHEN pa.payment.direction = com.smartgrocery.enums.PaymentDirection.OUTBOUND
                     THEN pa.allocatedAmount
                     ELSE -pa.allocatedAmount
                END
            ), 0)
            FROM PaymentAllocation pa
            WHERE pa.purchase.id IN :purchaseIds
            GROUP BY pa.purchase.id
            """)
    List<Object[]> sumAllocatedByPurchaseIds(@Param("purchaseIds") List<Long> purchaseIds);

    @Query("""
            SELECT pa FROM PaymentAllocation pa
            LEFT JOIN FETCH pa.sale s
            LEFT JOIN FETCH pa.purchase pu
            WHERE pa.payment.id IN :paymentIds
            """)
    List<PaymentAllocation> findByPaymentIdInWithTargets(@Param("paymentIds") List<Long> paymentIds);
}
