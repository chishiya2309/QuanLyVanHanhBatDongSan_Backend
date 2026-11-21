package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DocumentMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateTemplateInfoRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentTemplateDetailResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.TemplateVersionResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DocumentTemplateRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.ExportedDocumentRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.TemplateVersionRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.DocumentTemplateServiceImpl;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentTemplateServiceTest {

    @Mock
    private DocumentTemplateRepository templateRepository;

    @Mock
    private TemplateVersionRepository versionRepository;

    @Mock
    private ExportedDocumentRepository exportedDocumentRepository;

    @Mock
    private HostRepository hostRepository;

    @Spy
    private TemplateVariableRegistry variableRegistry = new TemplateVariableRegistry();

    @Spy
    private DocumentTemplateParser templateParser = new DocumentTemplateParser();

    @Mock
    private FileStorageService fileStorageService;

    @InjectMocks
    private DocumentTemplateServiceImpl documentTemplateService;

    private UUID hostId;
    private Host host;
    private byte[] sampleDocxBytes;

    @BeforeEach
    void setUp() throws IOException {
        hostId = UUID.randomUUID();
        host = mock(Host.class);
        lenient().when(host.getId()).thenReturn(hostId);

        // Tạo tệp docx mẫu trong bộ nhớ có chứa các biến {ten_khach_thue}, {so_cccd}, {gia_thue}
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFParagraph p = doc.createParagraph();
            p.createRun().setText("HỢP ĐỒNG THUÊ CHO {khach_thue_ten} CÓ CCCD {khach_thue_cccd} GIÁ {gia_thue}");
            doc.write(out);
            sampleDocxBytes = out.toByteArray();
        }
    }

    @Test
    @DisplayName("TC-UC77-03: Tải lên file sai định dạng (.exe) -> Ném BadRequestException")
    void uploadTemplate_invalidFormat_throwsBadRequest() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "script.exe", "application/octet-stream", "some bytes".getBytes()
        );

        assertThatThrownBy(() -> documentTemplateService.uploadTemplate(
                hostId, file, "Mẫu test", TemplateType.RENTAL_CONTRACT, "Mô tả", false
        )).isInstanceOf(BadRequestException.class)
          .hasMessage(DocumentMessages.TEMPLATE_FILE_INVALID_FORMAT);
    }

    @Test
    @DisplayName("TC-UC77-04: Tải lên file vượt quá 10MB -> Ném BadRequestException")
    void uploadTemplate_fileTooLarge_throwsBadRequest() {
        byte[] largeBytes = new byte[11 * 1024 * 1024];
        MockMultipartFile file = new MockMultipartFile(
                "file", "large.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", largeBytes
        );

        assertThatThrownBy(() -> documentTemplateService.uploadTemplate(
                hostId, file, "Mẫu test", TemplateType.RENTAL_CONTRACT, "Mô tả", false
        )).isInstanceOf(BadRequestException.class)
          .hasMessage(DocumentMessages.TEMPLATE_FILE_TOO_LARGE);
    }

    @Test
    @DisplayName("TC-UC77-05: Tải lên file .docx hợp lệ -> Tạo DocumentTemplate v1, auto isDefault=true nếu là mẫu đầu tiên")
    void uploadTemplate_validDocx_createsTemplateAndVersion1() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "hopdong.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", sampleDocxBytes
        );

        when(hostRepository.findById(hostId)).thenReturn(Optional.of(host));
        when(templateRepository.existsByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.RENTAL_CONTRACT))
                .thenReturn(false);

        FileStorageService.StoredFile storedFile = new FileStorageService.StoredFile(
                "/api/v1/document-templates/files/templates/hopdong.docx",
                "templates/" + hostId + "/hopdong.docx",
                "hopdong.docx",
                (long) sampleDocxBytes.length
        );
        when(fileStorageService.store(any(), any(), any())).thenReturn(storedFile);

        when(templateRepository.save(any(DocumentTemplate.class))).thenAnswer(invocation -> {
            DocumentTemplate dt = invocation.getArgument(0);
            dt.setId(UUID.randomUUID());
            return dt;
        });

        DocumentTemplateDetailResponse response = documentTemplateService.uploadTemplate(
                hostId, file, "Mẫu Hợp đồng chuẩn", TemplateType.RENTAL_CONTRACT, "Mô tả hợp đồng", false
        );

        assertThat(response).isNotNull();
        assertThat(response.name()).isEqualTo("Mẫu Hợp đồng chuẩn");
        assertThat(response.type()).isEqualTo(TemplateType.RENTAL_CONTRACT);
        assertThat(response.isDefault()).isTrue(); // Tự động gán default vì chưa có mẫu active nào
        assertThat(response.currentVersionNo()).isEqualTo(1);
        assertThat(response.currentDetectedVariables()).contains("{khach_thue_ten}", "{khach_thue_cccd}", "{gia_thue}");
    }

    @Test
    @DisplayName("TC-UC77-06: Thay thế file mẫu (replaceFileVersion) -> Tạo version mới versionNo = 2, version cũ giữ nguyên")
    void replaceFileVersion_success_createsVersion2() {
        UUID templateId = UUID.randomUUID();
        DocumentTemplate template = DocumentTemplate.builder()
                .id(templateId)
                .host(host)
                .name("Mẫu HĐ")
                .type(TemplateType.RENTAL_CONTRACT)
                .active(true)
                .build();

        TemplateVersion v1 = TemplateVersion.builder()
                .id(UUID.randomUUID())
                .template(template)
                .versionNo(1)
                .fileName("v1.docx")
                .fileKey("key1")
                .fileUrl("url1")
                .fileSize(100L)
                .fileType("DOCX")
                .build();
        template.addVersion(v1);

        when(templateRepository.findByIdAndHost_IdForUpdate(templateId, hostId)).thenReturn(Optional.of(template));
        when(versionRepository.findMaxVersionNoByTemplateId(templateId)).thenReturn(1);

        FileStorageService.StoredFile storedFile = new FileStorageService.StoredFile(
                "url2", "key2", "v2.docx", (long) sampleDocxBytes.length
        );
        when(fileStorageService.store(any(), any(), any())).thenReturn(storedFile);

        MockMultipartFile file = new MockMultipartFile(
                "file", "v2.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", sampleDocxBytes
        );

        TemplateVersionResponse response = documentTemplateService.replaceFileVersion(
                hostId, templateId, file, "Cập nhật điều khoản thanh toán"
        );

        assertThat(response).isNotNull();
        assertThat(response.versionNo()).isEqualTo(2);
        assertThat(response.changeNote()).isEqualTo("Cập nhật điều khoản thanh toán");
        assertThat(template.getVersions()).hasSize(2);
    }

    @Test
    @DisplayName("TC-UC77-07: Đặt làm mặc định (setDefault) -> Template B là default, template A gỡ default")
    void setDefaultTemplate_success() {
        UUID templateId = UUID.randomUUID();
        DocumentTemplate template = DocumentTemplate.builder()
                .id(templateId)
                .host(host)
                .name("Mẫu B")
                .type(TemplateType.RENTAL_CONTRACT)
                .active(true)
                .isDefault(false)
                .build();

        when(templateRepository.findByIdAndHost_IdForUpdate(templateId, hostId)).thenReturn(Optional.of(template));
        when(templateRepository.save(any(DocumentTemplate.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DocumentTemplateDetailResponse response = documentTemplateService.setDefaultTemplate(hostId, templateId);

        assertThat(response.isDefault()).isTrue();
        verify(templateRepository).unsetOtherDefaults(hostId, TemplateType.RENTAL_CONTRACT, templateId);
    }

    @Test
    @DisplayName("TC-UC77-08: Đổi type khi mẫu đã từng dùng để xuất -> Ném ConflictException")
    void updateTemplateInfo_typeChangeUsed_throwsConflict() {
        UUID templateId = UUID.randomUUID();
        DocumentTemplate template = DocumentTemplate.builder()
                .id(templateId)
                .host(host)
                .name("Mẫu HĐ")
                .type(TemplateType.RENTAL_CONTRACT)
                .active(true)
                .build();

        when(templateRepository.findByIdAndHost_Id(templateId, hostId)).thenReturn(Optional.of(template));
        when(exportedDocumentRepository.existsByTemplateId(templateId)).thenReturn(true);

        UpdateTemplateInfoRequest request = UpdateTemplateInfoRequest.builder()
                .name("Tên mới")
                .type(TemplateType.DEPOSIT_CONTRACT)
                .build();

        assertThatThrownBy(() -> documentTemplateService.updateTemplateInfo(hostId, templateId, request))
                .isInstanceOf(ConflictException.class)
                .hasMessage(DocumentMessages.TEMPLATE_TYPE_CANNOT_CHANGE_USED);
    }

    @Test
    @DisplayName("TC-UC77-09: Ngừng sử dụng mẫu (deactivate) -> active=false, gỡ cờ default")
    void deactivateTemplate_success() {
        UUID templateId = UUID.randomUUID();
        DocumentTemplate template = DocumentTemplate.builder()
                .id(templateId)
                .host(host)
                .name("Mẫu HĐ")
                .type(TemplateType.RENTAL_CONTRACT)
                .active(true)
                .isDefault(true)
                .build();

        when(templateRepository.findByIdAndHost_IdForUpdate(templateId, hostId)).thenReturn(Optional.of(template));
        when(templateRepository.countByHost_IdAndTypeAndActiveTrue(hostId, TemplateType.RENTAL_CONTRACT)).thenReturn(2L);
        when(templateRepository.save(any(DocumentTemplate.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DocumentTemplateDetailResponse response = documentTemplateService.deactivateTemplate(hostId, templateId);

        assertThat(response.active()).isFalse();
        assertThat(response.isDefault()).isFalse();
    }

    @Test
    @DisplayName("TC-UC77-10: Tra cứu danh sách biến hỗ trợ cho RENTAL_CONTRACT -> Trả về danh sách đầy đủ")
    void getSupportedVariables_rentalContract_returnsVariables() {
        var vars = documentTemplateService.getSupportedVariables(TemplateType.RENTAL_CONTRACT);

        assertThat(vars).isNotEmpty();
        List<String> keys = vars.stream().map(v -> v.key()).toList();
        assertThat(keys).contains("{chu_nha_ten}", "{khach_thue_ten}", "{khach_thue_cccd}", "{gia_thue}", "{ngay_bat_dau}");
    }
}
