package com.smartgrocery.repository;

import com.smartgrocery.entity.ReturnItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReturnItemRepository extends JpaRepository<ReturnItem, Long> {

    @Query("""
            SELECT ri.saleItem.id, COALESCE(SUM(ri.quantity), 0)
            FROM ReturnItem ri
            WHERE ri.productReturn.sale.id = :saleId
              AND ri.productReturn.status = 'COMPLETED'
            GROUP BY ri.saleItem.id
            """)
    List<Object[]> sumReturnedQuantityBySaleId(@Param("saleId") Long saleId);

    @Query("""
            SELECT ri.saleItem.id, COALESCE(SUM(ri.refundAmount), 0)
            FROM ReturnItem ri
            WHERE ri.productReturn.sale.id = :saleId
              AND ri.productReturn.status = 'COMPLETED'
            GROUP BY ri.saleItem.id
            """)
    List<Object[]> sumRefundedAmountBySaleId(@Param("saleId") Long saleId);
}
