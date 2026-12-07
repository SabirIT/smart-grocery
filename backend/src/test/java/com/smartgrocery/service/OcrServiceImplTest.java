package com.smartgrocery.service;

import com.smartgrocery.dto.request.OcrVerifyRequest;
import com.smartgrocery.dto.response.OcrRecordResponse;
import com.smartgrocery.dto.response.ProductBatchResponse;
import com.smartgrocery.dto.response.ProductResponse;
import com.smartgrocery.entity.OcrRecord;
import com.smartgrocery.entity.Product;
import com.smartgrocery.entity.ProductBatch;
import com.smartgrocery.entity.User;
import com.smartgrocery.enums.OcrStatus;
import com.smartgrocery.enums.ProductUnit;
import com.smartgrocery.exception.BusinessRuleException;
import com.smartgrocery.mapper.OcrRecordMapper;
import com.smartgrocery.repository.OcrRecordRepository;
import com.smartgrocery.repository.ProductBatchRepository;
import com.smartgrocery.repository.ProductRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.impl.OcrServiceImpl;
import com.smartgrocery.util.PackagingOcrParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OcrServiceImplTest {

    @Mock
    private OcrRecordRepository ocrRecordRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductBatchRepository productBatchRepository;
    @Mock
    private ImageStorageService imageStorageService;
    @Mock
    private OcrTextExtractor ocrTextExtractor;
    @Mock
    private ProductService productService;
    @Mock
    private ProductBatchService productBatchService;
    @Mock
    private AuditLogService auditLogService;

    private OcrServiceImpl ocrService;

    @BeforeEach
    void setUp() {
        ocrService = new OcrServiceImpl(
                ocrRecordRepository,
                userRepository,
                productRepository,
                productBatchRepository,
                imageStorageService,
                ocrTextExtractor,
                new PackagingOcrParser(),
                productService,
                productBatchService,
                new OcrRecordMapper(),
                auditLogService
        );
    }

    @Test
    void extractFromImage_savesPendingOcrRecordWithParsedFields() {
        MockMultipartFile file = new MockMultipartFile("file", "pack.jpg", "image/jpeg", new byte[]{1, 2, 3});
        User staff = User.builder().id(2L).username("staff1").build();

        when(userRepository.findById(2L)).thenReturn(Optional.of(staff));
        when(imageStorageService.storeOcrImage(file))
                .thenReturn(new ImageStorageService.StoredImage("ocr/uuid.jpg", "pack.jpg", "image/jpeg", 3L));
        when(imageStorageService.resolveSafePath("ocr/uuid.jpg")).thenReturn(Path.of("uploads/ocr/uuid.jpg"));
        when(ocrTextExtractor.extractText(any())).thenReturn("""
                Amul
                Amul Butter 500g
                MRP Rs. 285.00
                LOT: B99
                EXP: 20/04/2027
                8901262150101
                """);
        when(ocrRecordRepository.save(any(OcrRecord.class))).thenAnswer(inv -> {
            OcrRecord rec = inv.getArgument(0);
            rec.setId(11L);
            rec.setCreatedAt(Instant.now());
            return rec;
        });

        OcrRecordResponse res = ocrService.extractFromImage(file, 2L);

        assertEquals(11L, res.id());
        assertEquals(OcrStatus.PENDING, res.status());
        assertEquals(new BigDecimal("285.00"), res.extractedMrp());
        assertEquals("B99", res.extractedLotNumber());
        assertEquals("8901262150101", res.extractedBarcode());
    }

    @Test
    void extractFromImage_recordsFailedStatusWhenOcrEngineThrows() {
        MockMultipartFile file = new MockMultipartFile("file", "blur.jpg", "image/jpeg", new byte[]{1, 2, 3});
        User staff = User.builder().id(2L).username("staff1").build();

        when(userRepository.findById(2L)).thenReturn(Optional.of(staff));
        when(imageStorageService.storeOcrImage(file))
                .thenReturn(new ImageStorageService.StoredImage("ocr/blur.jpg", "blur.jpg", "image/jpeg", 3L));
        when(imageStorageService.resolveSafePath("ocr/blur.jpg")).thenReturn(Path.of("uploads/ocr/blur.jpg"));
        when(ocrTextExtractor.extractText(any()))
                .thenThrow(new BusinessRuleException("OCR_ENGINE_ERROR", "OCR engine failed"));
        when(ocrRecordRepository.save(any(OcrRecord.class))).thenAnswer(inv -> {
            OcrRecord rec = inv.getArgument(0);
            rec.setId(12L);
            return rec;
        });

        OcrRecordResponse res = ocrService.extractFromImage(file, 2L);

        assertEquals(OcrStatus.FAILED, res.status());
        assertEquals("OCR engine failed", res.errorMessage());
    }

    @Test
    void verifyAndSave_createsProductAndBatchAndMarksVerified() {
        User staff = User.builder().id(2L).username("staff1").build();
        OcrRecord pending = OcrRecord.builder()
                .id(11L)
                .uploadedBy(staff)
                .imagePath("ocr/uuid.jpg")
                .originalFilename("pack.jpg")
                .contentType("image/jpeg")
                .fileSizeBytes(100L)
                .status(OcrStatus.PENDING)
                .build();

        LocalDate exp = LocalDate.now().plusDays(90);
        OcrVerifyRequest verifyReq = new OcrVerifyRequest(
                null, 1L, "Amul Butter 500g", "Amul", "8901262150101", null,
                ProductUnit.PACK, new BigDecimal("12.00"), 10,
                "B99", LocalDate.now().minusDays(5), exp,
                new BigDecimal("285.00"), new BigDecimal("280.00"), new BigDecimal("240.00"), 20, null
        );

        ProductResponse createdProduct = new ProductResponse(
                50L, 1L, "Dairy", "Amul Butter 500g", "Amul", "8901262150101", null,
                ProductUnit.PACK, new BigDecimal("12.00"), 10, "ocr/uuid.jpg", true, Instant.now(), Instant.now()
        );
        ProductBatchResponse createdBatch = new ProductBatchResponse(
                80L, 50L, "Amul Butter 500g", "Amul", "8901262150101", "B99",
                LocalDate.now().minusDays(5), exp, new BigDecimal("285.00"), new BigDecimal("280.00"),
                new BigDecimal("240.00"), 20, 20, 0, 0, 0, "qr-80", true, false, false, Instant.now()
        );

        when(ocrRecordRepository.findByIdWithAssociations(11L)).thenReturn(Optional.of(pending));
        when(productService.createProduct(any(), eq(2L))).thenReturn(createdProduct);
        when(productBatchService.createBatch(any(), eq(2L))).thenReturn(createdBatch);
        when(productRepository.getReferenceById(50L)).thenReturn(Product.builder().id(50L).build());
        when(productBatchRepository.getReferenceById(80L)).thenReturn(ProductBatch.builder().id(80L).build());
        when(ocrRecordRepository.save(any(OcrRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        OcrRecordResponse res = ocrService.verifyAndSave(11L, verifyReq, 2L);

        assertEquals(OcrStatus.VERIFIED, res.status());
        assertEquals(50L, res.linkedProductId());
        assertEquals(80L, res.linkedBatchId());
        assertNotNull(res.verifiedAt());
        verify(auditLogService).record(eq(2L), eq("OCR_VERIFIED"), eq("OcrRecord"), eq(11L), any());
    }

    @Test
    void verifyAndSave_blocksReverifyingAlreadyVerifiedScan() {
        OcrRecord alreadyVerified = OcrRecord.builder().id(11L).status(OcrStatus.VERIFIED).build();
        when(ocrRecordRepository.findByIdWithAssociations(11L)).thenReturn(Optional.of(alreadyVerified));

        OcrVerifyRequest req = new OcrVerifyRequest(
                50L, null, null, null, null, null, null, null, null,
                "B99", null, LocalDate.now().plusDays(10),
                new BigDecimal("100.00"), null, new BigDecimal("80.00"), 5, null
        );

        assertThrows(BusinessRuleException.class, () -> ocrService.verifyAndSave(11L, req, 2L));
    }
}
