package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DocumentMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentExportOptionsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExportedDocumentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ExportCmd;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.DocumentExportServiceImpl;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentExportServiceTest {

    @Mock
    private DocumentTemplateRepository documentTemplateRepository;
    @Mock
    private TemplateVersionRepository templateVersionRepository;
    @Mock
    private ExportedDocumentRepository exportedDocumentRepository;
    @Mock
    private RentalContractRepository rentalContractRepository;
    @Mock
    private DepositContractRepository depositContractRepository;
    @Mock
    private HandoverReportRepository handoverReportRepository;
    @Mock
    private HostRepository hostRepository;
    @Mock
    private FileStorageService fileStorageService;
    @Mock
    private DocumentGenerator documentGenerator;
    @Mock
    private PdfWatermarkService pdfWatermarkService;
    @Mock
    private PreviewSessionManager previewSessionManager;
    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();
    @Mock
    private DocumentTemplateParser documentTemplateParser;

    @Mock
    private DocumentDataExtractor contractExtractor;
    @Mock
    private DocumentDataExtractor handoverExtractor;

    private DocumentExportServiceImpl exportService;

    private UUID hostId;
    private UUID rentalContractId;
    private UUID templateId;
    private UUID templateVersionId;
    private Host host;
    private RentalContract rentalContract;
    private DocumentTemplate template;
    private TemplateVersion templateVersion;

    @BeforeEach
    void setUp() {
        lenient().when(contractExtractor.supports(TemplateType.RENTAL_CONTRACT)).thenReturn(true);
        lenient().when(contractExtractor.supports(TemplateType.DEPOSIT_CONTRACT)).thenReturn(true);
        lenient().when(handoverExtractor.supports(TemplateType.HANDOVER)).thenReturn(true);

        List<DocumentDataExtractor> extractors = List.of(contractExtractor, handoverExtractor);

        exportService = new DocumentExportServiceImpl(
                extractors,
                documentTemplateRepository,
                templateVersionRepository,
                exportedDocumentRepository,
                rentalContractRepository,
                depositContractRepository,
                handoverReportRepository,
                hostRepository,
                fileStorageService,
                documentGenerator,
                pdfWatermarkService,
                previewSessionManager,
                objectMapper,
                documentTemplateParser
        );

        hostId = UUID.randomUUID();
        rentalContractId = UUID.randomUUID();
        templateId = UUID.randomUUID();
        templateVersionId = UUID.randomUUID();

        host = mock(Host.class);
        lenient().when(host.getId()).thenReturn(hostId);

        rentalContract = new RentalContract();
        rentalContract.setId(rentalContractId);
        rentalContract.setHost(host);
        rentalContract.setContractNumber("HDT-2026-001");
        rentalContract.setStatus(RentalStatus.ACTIVE);

        template = DocumentTemplate.builder()
                .id(templateId)
                .host(host)
                .name("Mẫu Hợp Đồng Thuê Chuẩn")
                .type(TemplateType.RENTAL_CONTRACT)
                .isDefault(true)
                .active(true)
                .build();

        templateVersion = TemplateVersion.builder()
                .id(templateVersionId)
                .template(template)
                .versionNo(1)
                .fileName("mau_hd.docx")
                .fileKey("templates/mau_hd.docx")
                .fileType("DOCX")
                .detectedVariables(List.of("{khach_thue_ten}", "{tien_thue}", "{custom_note}"))
                .build();
    }

    @Test
    @DisplayName("TC-UC78-02: Ném 404 khi nguồn không tồn tại hoặc khác Host")
    void testSourceNotFound() {
        when(rentalContractRepository.findByIdAndHost_Id(rentalContractId, hostId)).thenReturn(Optional.empty());

        ExportCmd cmd = ExportCmd.builder()
                .sourceType(TemplateType.RENTAL_CONTRACT)
                .sourceId(rentalContractId)
                .build();

        assertThatThrownBy(() -> exportService.export(cmd, hostId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(DocumentMessages.DOCUMENT_SOURCE_NOT_FOUND);
    }

    @Test
    @DisplayName("TC-UC78-05: Chặn xuất chính thức khi hợp đồng ở trạng thái DRAFT")
    void testDraftRentalContractCannotExport() {
        rentalContract.setStatus(RentalStatus.DRAFT);
        when(rentalContractRepository.findByIdAndHost_Id(rentalContractId, hostId)).thenReturn(Optional.of(rentalContract));

        ExportCmd cmd = ExportCmd.builder()
                .sourceType(TemplateType.RENTAL_CONTRACT)
                .sourceId(rentalContractId)
                .build();

        assertThatThrownBy(() -> exportService.export(cmd, hostId))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining(DocumentMessages.CONTRACT_DRAFT_CANNOT_EXPORT);
    }

    @Test
    @DisplayName("TC-UC78-03: Ném 404 khi không truyền versionId và chưa cấu hình mẫu mặc định active")
    void testTemplateDefaultNotFound() {
        when(rentalContractRepository.findByIdAndHost_Id(rentalContractId, hostId)).thenReturn(Optional.of(rentalContract));
        when(documentTemplateRepository.findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.RENTAL_CONTRACT))
                .thenReturn(Optional.empty());

        ExportCmd cmd = ExportCmd.builder()
                .sourceType(TemplateType.RENTAL_CONTRACT)
                .sourceId(rentalContractId)
                .build();

        assertThatThrownBy(() -> exportService.export(cmd, hostId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(DocumentMessages.TEMPLATE_DEFAULT_NOT_FOUND);
    }

    @Test
    @DisplayName("TC-UC78-04: Ném 404 khi template version không thuộc quyền sở hữu của Host")
    void testTemplateVersionNotFoundForHost() {
        when(rentalContractRepository.findByIdAndHost_Id(rentalContractId, hostId)).thenReturn(Optional.of(rentalContract));
        when(templateVersionRepository.findByIdAndTemplate_Host_Id(templateVersionId, hostId))
                .thenReturn(Optional.empty());

        ExportCmd cmd = ExportCmd.builder()
                .sourceType(TemplateType.RENTAL_CONTRACT)
                .sourceId(rentalContractId)
                .templateVersionId(templateVersionId)
                .build();

        assertThatThrownBy(() -> exportService.export(cmd, hostId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(DocumentMessages.TEMPLATE_NOT_FOUND);
    }

    @Test
    @DisplayName("TC-UC78-06 & Trường hợp 2: Xuất chính thức, ghi đè overrideValues (biến ngoài quy ước) và lưu ExportedDocument")
    void testExportSuccessWithCustomVariables() {
        when(rentalContractRepository.findByIdAndHost_Id(rentalContractId, hostId)).thenReturn(Optional.of(rentalContract));
        when(templateVersionRepository.findByIdAndTemplate_Host_Id(templateVersionId, hostId)).thenReturn(Optional.of(templateVersion));

        Map<String, String> initialValues = new HashMap<>();
        initialValues.put("khach_thue_ten", "Nguyễn Văn A");
        DocumentData docData = DocumentData.builder()
                .type(TemplateType.RENTAL_CONTRACT)
                .values(initialValues)
                .build();
        when(contractExtractor.extract(rentalContractId, hostId)).thenReturn(docData);

        byte[] fakeTemplateBytes = "fake docx".getBytes();
        when(fileStorageService.readBytes("templates/mau_hd.docx")).thenReturn(fakeTemplateBytes);

        byte[] fakePdfBytes = "fake generated pdf".getBytes();
        when(documentGenerator.generate(eq(fakeTemplateBytes), eq("DOCX"), any(DocumentData.class), eq("PDF")))
                .thenReturn(fakePdfBytes);

        when(fileStorageService.store(any(byte[].class), anyString(), eq("exported_docs")))
                .thenReturn(new FileStorageService.StoredFile("/files/exported_docs/1.pdf", "exported_docs/1.pdf", "1.pdf", 1024L));

        when(hostRepository.getReferenceById(hostId)).thenReturn(host);

        when(exportedDocumentRepository.save(any(ExportedDocument.class))).thenAnswer(invocation -> {
            ExportedDocument saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        // Host provides override values from Review Table: custom variable "custom_note"
        Map<String, String> overrides = new HashMap<>();
        overrides.put("custom_note", "Nội dung biến ngoài quy ước được người dùng nhập");

        ExportCmd cmd = ExportCmd.builder()
                .sourceType(TemplateType.RENTAL_CONTRACT)
                .sourceId(rentalContractId)
                .templateVersionId(templateVersionId)
                .format("PDF")
                .overrideValues(overrides)
                .build();

        ExportedDocumentResponse response = exportService.export(cmd, hostId);

        assertThat(response).isNotNull();
        assertThat(response.getFormat()).isEqualTo("PDF");
        assertThat(response.getDownloadUrl()).contains("/api/v1/documents/");

        // Verify that custom variable was merged into the snapshot and data passed to generator
        assertThat(docData.getValues().get("custom_note")).isEqualTo("Nội dung biến ngoài quy ước được người dùng nhập");
        verify(exportedDocumentRepository, times(1)).save(any(ExportedDocument.class));
    }

    @Test
    @DisplayName("TC-UC79-04 / TC-UC79-06: Xem trước hợp đồng DRAFT cho phép với watermark 'BẢN NHÁP', KHÔNG lưu bản ghi CSDL")
    void testPreviewDraftContractSuccess() {
        rentalContract.setStatus(RentalStatus.DRAFT);
        when(rentalContractRepository.findByIdAndHost_Id(rentalContractId, hostId)).thenReturn(Optional.of(rentalContract));
        when(templateVersionRepository.findByIdAndTemplate_Host_Id(templateVersionId, hostId)).thenReturn(Optional.of(templateVersion));

        DocumentData docData = DocumentData.builder().type(TemplateType.RENTAL_CONTRACT).values(new HashMap<>()).build();
        when(contractExtractor.extract(rentalContractId, hostId)).thenReturn(docData);

        byte[] fakeTemplateBytes = "fake docx".getBytes();
        when(fileStorageService.readBytes("templates/mau_hd.docx")).thenReturn(fakeTemplateBytes);
        byte[] fakePdfBytes = "fake pdf".getBytes();
        when(documentGenerator.generate(any(), any(), any(), eq("PDF"))).thenReturn(fakePdfBytes);

        byte[] watermarkedPdf = "watermarked pdf".getBytes();
        when(pdfWatermarkService.addWatermark(eq(fakePdfBytes), eq("BAN NHAP - CHUA XAC NHAN"))).thenReturn(watermarkedPdf);

        DocumentPreviewResponse previewResp = DocumentPreviewResponse.builder()
                .previewToken("test-token-123")
                .previewUrl("/api/v1/documents/preview/test-token-123")
                .build();
        when(previewSessionManager.createSession(any(), eq(hostId), anyString(), eq(templateVersionId), anyInt()))
                .thenReturn(previewResp);

        ExportCmd cmd = ExportCmd.builder()
                .sourceType(TemplateType.RENTAL_CONTRACT)
                .sourceId(rentalContractId)
                .templateVersionId(templateVersionId)
                .build();

        DocumentPreviewResponse result = exportService.preview(cmd, hostId);

        assertThat(result).isNotNull();
        assertThat(result.getPreviewToken()).isEqualTo("test-token-123");

        // Verify CSDL is NEVER touched during preview (Transient Invariant)
        verify(exportedDocumentRepository, never()).save(any());
        verify(fileStorageService, never()).store(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("Lấy danh sách tùy chọn xuất (Bảng soát xét dữ liệu): trả về danh sách biến và giá trị trích xuất")
    void testGetExportOptions() {
        when(rentalContractRepository.findByIdAndHost_Id(rentalContractId, hostId)).thenReturn(Optional.of(rentalContract));

        Map<String, String> extracted = new HashMap<>();
        extracted.put("khach_thue_ten", "Lê Thị B");
        DocumentData docData = DocumentData.builder()
                .type(TemplateType.RENTAL_CONTRACT)
                .values(extracted)
                .build();
        when(contractExtractor.extract(rentalContractId, hostId)).thenReturn(docData);

        when(documentTemplateRepository.findByHost_IdAndActive(eq(hostId), eq(true), any()))
                .thenReturn(List.of(template));
        when(templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(templateId))
                .thenReturn(Optional.of(templateVersion));

        DocumentExportOptionsResponse options = exportService.getExportOptions(TemplateType.RENTAL_CONTRACT, rentalContractId, hostId);

        assertThat(options).isNotNull();
        assertThat(options.isEligibleForExport()).isTrue();
        assertThat(options.getExtractedData().getValues().get("khach_thue_ten")).isEqualTo("Lê Thị B");
        assertThat(options.getAvailableTemplates()).hasSize(1);
        assertThat(options.getTemplateVariables()).contains("{custom_note}");
    }
}
