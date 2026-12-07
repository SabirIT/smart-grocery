package com.smartgrocery.repository;

import com.smartgrocery.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    boolean existsByBarcodeIgnoreCase(String barcode);

    boolean existsByBarcodeIgnoreCaseAndIdNot(String barcode, Long id);

    @Query("SELECT p FROM Product p JOIN FETCH p.category WHERE p.id = :id")
    Optional<Product> findByIdWithCategory(@Param("id") Long id);

    @Query("SELECT p FROM Product p JOIN FETCH p.category WHERE LOWER(p.barcode) = LOWER(:barcode)")
    Optional<Product> findByBarcodeWithCategory(@Param("barcode") String barcode);

    @Query("SELECT p FROM Product p JOIN FETCH p.category WHERE p.active = true ORDER BY p.name ASC")
    List<Product> findAllActiveWithCategory();

    @Query(
            value = """
                    SELECT p FROM Product p
                    JOIN FETCH p.category c
                    WHERE (:categoryId IS NULL OR c.id = :categoryId)
                      AND (:active IS NULL OR p.active = :active)
                      AND (:search IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR LOWER(p.brand) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR LOWER(p.barcode) LIKE LOWER(CONCAT('%', :search, '%')))
                    """,
            countQuery = """
                    SELECT COUNT(p) FROM Product p
                    WHERE (:categoryId IS NULL OR p.category.id = :categoryId)
                      AND (:active IS NULL OR p.active = :active)
                      AND (:search IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR LOWER(p.brand) LIKE LOWER(CONCAT('%', :search, '%'))
                           OR LOWER(p.barcode) LIKE LOWER(CONCAT('%', :search, '%')))
                    """
    )
    Page<Product> searchProducts(
            @Param("search") String search,
            @Param("categoryId") Long categoryId,
            @Param("active") Boolean active,
            Pageable pageable
    );
}
