package com.smartgrocery.repository;

import com.smartgrocery.entity.Supplier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {

    boolean existsByContactNumber(String contactNumber);

    boolean existsByContactNumberAndIdNot(String contactNumber, Long id);

    @Query("""
            SELECT s FROM Supplier s
            WHERE (:active IS NULL OR s.active = :active)
              AND (:search IS NULL OR LOWER(s.name) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR s.contactNumber LIKE CONCAT('%', :search, '%'))
            """)
    Page<Supplier> searchSuppliers(
            @Param("search") String search,
            @Param("active") Boolean active,
            Pageable pageable
    );
}
