package com.smartgrocery.repository;

import com.smartgrocery.entity.OcrRecord;
import com.smartgrocery.enums.OcrStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface OcrRecordRepository extends JpaRepository<OcrRecord, Long> {

    @Query("""
            SELECT o FROM OcrRecord o
            JOIN FETCH o.uploadedBy
            LEFT JOIN FETCH o.linkedProduct
            LEFT JOIN FETCH o.linkedBatch
            WHERE o.id = :id
            """)
    Optional<OcrRecord> findByIdWithAssociations(@Param("id") Long id);

    @Query(
            value = """
                    SELECT o FROM OcrRecord o
                    JOIN FETCH o.uploadedBy
                    LEFT JOIN FETCH o.linkedProduct
                    LEFT JOIN FETCH o.linkedBatch
                    WHERE (:status IS NULL OR o.status = :status)
                    ORDER BY o.createdAt DESC, o.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(o) FROM OcrRecord o
                    WHERE (:status IS NULL OR o.status = :status)
                    """
    )
    Page<OcrRecord> findByStatusFiltered(@Param("status") OcrStatus status, Pageable pageable);
}
