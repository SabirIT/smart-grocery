package com.smartgrocery.entity;

import com.smartgrocery.enums.OcrStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "ocr_records")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OcrRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by", nullable = false)
    private User uploadedBy;

    @Column(name = "image_path", nullable = false, length = 255)
    private String imagePath;

    @Column(name = "original_filename", nullable = false, length = 180)
    private String originalFilename;

    @Column(name = "content_type", nullable = false, length = 60)
    private String contentType;

    @Column(name = "file_size_bytes", nullable = false)
    private Long fileSizeBytes;

    @Column(name = "raw_ocr_text", columnDefinition = "TEXT")
    private String rawOcrText;

    @Column(name = "extracted_product_name", length = 150)
    private String extractedProductName;

    @Column(name = "extracted_brand", length = 100)
    private String extractedBrand;

    @Column(name = "extracted_mfg_date")
    private LocalDate extractedMfgDate;

    @Column(name = "extracted_expiry_date")
    private LocalDate extractedExpiryDate;

    @Column(name = "extracted_mrp", precision = 12, scale = 2)
    private BigDecimal extractedMrp;

    @Column(name = "extracted_lot_number", length = 64)
    private String extractedLotNumber;

    @Column(name = "extracted_barcode", length = 64)
    private String extractedBarcode;

    @Column(name = "confidence_score", precision = 5, scale = 2)
    private BigDecimal confidenceScore;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "status",
            nullable = false,
            columnDefinition = "ENUM('PENDING','VERIFIED','FAILED','REJECTED')"
    )
    @Builder.Default
    private OcrStatus status = OcrStatus.PENDING;

    @Column(name = "error_message", length = 255)
    private String errorMessage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "linked_product_id")
    private Product linkedProduct;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "linked_batch_id")
    private ProductBatch linkedBatch;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }
}
