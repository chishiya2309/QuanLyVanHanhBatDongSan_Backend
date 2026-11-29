package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashVoucherExportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashVoucherDtos.CashVoucherExportResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CashVoucherExportServiceImplTest {

    @Mock private CashEntryJpaRepository cashEntryRepository;
    @Mock private DocumentTemplateRepository documentTemplateRepository;
    @Mock private TemplateVersionRepository templateVersionRepository;
    @Mock private ExportedDocumentRepository exportedDocumentRepository;
    @Mock private DocumentExportAuditLogRepository exportAuditLogRepository;
    @Mock private HostRepository hostRepository;
    @Mock private CashEntryDocumentDataExtractor extractor;
    @Mock private DocumentGenerator documentGenerator;
    @Mock private FileStorageService fileStorageService;
    @Mock private PdfWatermarkService pdfWatermarkService;
    @Mock private PreviewSessionManager previewSessionManager;
    @Mock private PlatformTransactionManager transactionManager;

    private final ObjectMapper json = JsonMapper.builder().build();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-20T08:00:00Z"), ZoneOffset.UTC);

    private CashVoucherExportServiceImpl service;

    private final UUID hostId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();
    private final UUID entryId = UUID.randomUUID();
    private final SessionIdentity identity = new SessionIdentity(
            UUID.randomUUID(),
            new Principal(accountId, AccountRole.HOST, hostId, null),
            "host@test.local"
    );

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new CashVoucherExportServiceImpl(
                cashEntryRepository,
                documentTemplateRepository,
                templateVersionRepository,
                exportedDocumentRepository,
                exportAuditLogRepository,
                hostRepository,
                extractor,
                documentGenerator,
                fileStorageService,
                pdfWatermarkService,
                previewSessionManager,
                json,
                clock,
                transactionManager
        );
    }

    @Test
    void export_mainFlowOut_usesDisbursementTemplateAndPersistsExportedDocument() {
        CashEntry entry = mockEntry(hostId, "OUT", null);
        TemplateVersion version = mockTemplateVersion(hostId, TemplateType.DISBURSEMENT, true);

        when(cashEntryRepository.findById(entryId)).thenReturn(Optional.of(entry));
        when(cashEntryRepository.isEntryReversed(hostId, entryId)).thenReturn(false);
        when(documentTemplateRepository.findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.DISBURSEMENT))
                .thenReturn(Optional.of(version.getTemplate()));
        when(templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(version.getTemplate().getId()))
                .thenReturn(Optional.of(version));
        when(exportedDocumentRepository.findFirstByEntryIdAndUsedVersion_IdAndFormatIgnoreCaseOrderByGeneratedAtDesc(
                entryId, version.getId(), "PDF")).thenReturn(Optional.empty());
        when(extractor.extract(entry, TemplateType.DISBURSEMENT))
                .thenReturn(DocumentData.builder().type(TemplateType.DISBURSEMENT).values(Map.of("voucherType", "PHIẾU CHI")).build());
        when(fileStorageService.readBytes("tpl/disbursement.docx")).thenReturn("docx-tpl".getBytes());
        when(documentGenerator.generate(any(), eq("DOCX"), any(), eq("PDF"))).thenReturn("%PDF-1.4".getBytes());
        when(fileStorageService.store(any(), anyString(), anyString()))
                .thenReturn(new FileStorageService.StoredFile("/files/pc.pdf", "exported_docs/vouchers/pc.pdf", "pc.pdf", 8L));
        when(hostRepository.getReferenceById(hostId)).thenReturn(mock(Host.class));
        UUID docId = UUID.randomUUID();
        when(exportedDocumentRepository.save(any(ExportedDocument.class))).thenAnswer(inv -> {
            ExportedDocument d = inv.getArgument(0);
            d.setId(docId);
            d.setGeneratedAt(clock.instant());
            return d;
        });

        CashVoucherExportResponse res = service.export(identity, entryId, new CashVoucherExportRequest(null, null));

        assertEquals(docId, res.exportedDocumentId());
        assertEquals(TemplateType.DISBURSEMENT, res.templateType());
        assertEquals("PDF", res.format());
        assertFalse(res.reusedFromCache());
        assertTrue(res.fileName().startsWith("Phieu_chi_"));
        verify(exportAuditLogRepository).save(argThat(log -> "EXPORT_CREATED".equals(log.getAction()) && entryId.equals(log.getEntryId())));
    }

    @Test
    void export_alt1aIn_usesReceiptTemplate() {
        CashEntry entry = mockEntry(hostId, "IN", null);
        TemplateVersion version = mockTemplateVersion(hostId, TemplateType.RECEIPT, true);

        when(cashEntryRepository.findById(entryId)).thenReturn(Optional.of(entry));
        when(cashEntryRepository.isEntryReversed(hostId, entryId)).thenReturn(false);
        when(documentTemplateRepository.findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.RECEIPT))
                .thenReturn(Optional.of(version.getTemplate()));
        when(templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(version.getTemplate().getId()))
                .thenReturn(Optional.of(version));
        when(exportedDocumentRepository.findFirstByEntryIdAndUsedVersion_IdAndFormatIgnoreCaseOrderByGeneratedAtDesc(
                entryId, version.getId(), "PDF")).thenReturn(Optional.empty());
        when(extractor.extract(entry, TemplateType.RECEIPT))
                .thenReturn(DocumentData.builder().type(TemplateType.RECEIPT).values(Map.of("voucherType", "PHIẾU THU")).build());
        when(fileStorageService.readBytes("tpl/receipt.docx")).thenReturn("docx-tpl".getBytes());
        when(documentGenerator.generate(any(), eq("DOCX"), any(), eq("PDF"))).thenReturn("%PDF-1.4".getBytes());
        when(fileStorageService.store(any(), anyString(), anyString()))
                .thenReturn(new FileStorageService.StoredFile("/files/pt.pdf", "exported_docs/vouchers/pt.pdf", "pt.pdf", 8L));
        when(hostRepository.getReferenceById(hostId)).thenReturn(mock(Host.class));
        when(exportedDocumentRepository.save(any(ExportedDocument.class))).thenAnswer(inv -> {
            ExportedDocument d = inv.getArgument(0);
            d.setId(UUID.randomUUID());
            return d;
        });

        CashVoucherExportResponse res = service.export(identity, entryId, null);

        assertEquals(TemplateType.RECEIPT, res.templateType());
        assertTrue(res.fileName().startsWith("Phieu_thu_"));
    }

    @Test
    void export_alt2aWrongTemplateType_throwsBadRequest() {
        CashEntry entry = mockEntry(hostId, "OUT", null);
        TemplateVersion receiptVersion = mockTemplateVersion(hostId, TemplateType.RECEIPT, true);

        when(cashEntryRepository.findById(entryId)).thenReturn(Optional.of(entry));
        when(cashEntryRepository.isEntryReversed(hostId, entryId)).thenReturn(false);
        when(templateVersionRepository.findByIdAndTemplate_Host_Id(receiptVersion.getId(), hostId))
                .thenReturn(Optional.of(receiptVersion));

        assertThrows(BadRequestException.class,
                () -> service.export(identity, entryId, new CashVoucherExportRequest(receiptVersion.getId(), "DOCX")));
    }

    @Test
    void preview_alt3a_appliesWatermarkAndDoesNotPersistExportedDocument() {
        CashEntry entry = mockEntry(hostId, "OUT", null);
        TemplateVersion version = mockTemplateVersion(hostId, TemplateType.DISBURSEMENT, true);
        DocumentPreviewResponse expectedPreview = DocumentPreviewResponse.builder()
                .previewToken("tok-1")
                .previewUrl("/api/v1/documents/preview/tok-1")
                .build();

        when(cashEntryRepository.findById(entryId)).thenReturn(Optional.of(entry));
        when(cashEntryRepository.isEntryReversed(hostId, entryId)).thenReturn(false);
        when(documentTemplateRepository.findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.DISBURSEMENT))
                .thenReturn(Optional.of(version.getTemplate()));
        when(templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(version.getTemplate().getId()))
                .thenReturn(Optional.of(version));
        when(extractor.extract(entry, TemplateType.DISBURSEMENT)).thenReturn(DocumentData.builder().type(TemplateType.DISBURSEMENT).build());
        when(fileStorageService.readBytes("tpl/disbursement.docx")).thenReturn("docx".getBytes());
        when(documentGenerator.generate(any(), eq("DOCX"), any(), eq("PDF"))).thenReturn("%PDF-raw".getBytes());
        when(pdfWatermarkService.addWatermark(any(), contains("XEM TRƯỚC"))).thenReturn("%PDF-watermarked".getBytes());
        when(previewSessionManager.createSession(any(), eq(hostId), anyString(), eq(version.getId()), eq(1)))
                .thenReturn(expectedPreview);

        DocumentPreviewResponse res = service.preview(identity, entryId, null);

        assertEquals("tok-1", res.getPreviewToken());
        verify(exportedDocumentRepository, never()).save(any());
        verify(exportAuditLogRepository).save(argThat(log -> "PREVIEW".equals(log.getAction())));
    }

    @Test
    void export_alt4aCacheHit_reusesExistingDocumentWithoutRegenerating() {
        CashEntry entry = mockEntry(hostId, "OUT", null);
        TemplateVersion version = mockTemplateVersion(hostId, TemplateType.DISBURSEMENT, true);
        UUID cachedDocId = UUID.randomUUID();
        ExportedDocument cached = ExportedDocument.builder()
                .id(cachedDocId)
                .entryId(entryId)
                .usedVersion(version)
                .fileKey("exported_docs/vouchers/existing.pdf")
                .fileName("Phieu_chi_existing.pdf")
                .format("PDF")
                .fileSize(1234L)
                .generatedAt(clock.instant())
                .build();

        when(cashEntryRepository.findById(entryId)).thenReturn(Optional.of(entry));
        when(cashEntryRepository.isEntryReversed(hostId, entryId)).thenReturn(false);
        when(documentTemplateRepository.findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.DISBURSEMENT))
                .thenReturn(Optional.of(version.getTemplate()));
        when(templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(version.getTemplate().getId()))
                .thenReturn(Optional.of(version));
        when(exportedDocumentRepository.findFirstByEntryIdAndUsedVersion_IdAndFormatIgnoreCaseOrderByGeneratedAtDesc(
                entryId, version.getId(), "PDF")).thenReturn(Optional.of(cached));
        when(fileStorageService.readBytes("exported_docs/vouchers/existing.pdf")).thenReturn("%PDF-cached".getBytes());

        CashVoucherExportResponse res = service.export(identity, entryId, null);

        assertTrue(res.reusedFromCache());
        assertEquals(cachedDocId, res.exportedDocumentId());
        verifyNoInteractions(documentGenerator);
        verify(exportAuditLogRepository).save(argThat(log -> "EXPORT_CACHE_HIT".equals(log.getAction())));
    }

    @Test
    void export_e1aForeignHost_throwsForbiddenAndLogsSecurityAudit() {
        CashEntry foreignEntry = mockEntry(UUID.randomUUID(), "OUT", null);
        when(cashEntryRepository.findById(entryId)).thenReturn(Optional.of(foreignEntry));

        FundingFailure ex = assertThrows(FundingFailure.class, () -> service.export(identity, entryId, null));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        ArgumentCaptor<DocumentExportAuditLog> captor = ArgumentCaptor.forClass(DocumentExportAuditLog.class);
        verify(exportAuditLogRepository).save(captor.capture());
        assertEquals("EXPORT_DENIED_FORBIDDEN", captor.getValue().getAction());
    }

    @Test
    void export_e2aNoTemplate_throwsBadRequest() {
        CashEntry entry = mockEntry(hostId, "OUT", null);
        when(cashEntryRepository.findById(entryId)).thenReturn(Optional.of(entry));
        when(cashEntryRepository.isEntryReversed(hostId, entryId)).thenReturn(false);
        when(documentTemplateRepository.findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.DISBURSEMENT))
                .thenReturn(Optional.empty());

        assertThrows(BadRequestException.class, () -> service.export(identity, entryId, null));
    }

    @Test
    void export_e3aRenderError_logsFailedAuditAndThrowsBadRequest() {
        CashEntry entry = mockEntry(hostId, "OUT", null);
        TemplateVersion version = mockTemplateVersion(hostId, TemplateType.DISBURSEMENT, true);

        when(cashEntryRepository.findById(entryId)).thenReturn(Optional.of(entry));
        when(cashEntryRepository.isEntryReversed(hostId, entryId)).thenReturn(false);
        when(documentTemplateRepository.findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.DISBURSEMENT))
                .thenReturn(Optional.of(version.getTemplate()));
        when(templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(version.getTemplate().getId()))
                .thenReturn(Optional.of(version));
        when(exportedDocumentRepository.findFirstByEntryIdAndUsedVersion_IdAndFormatIgnoreCaseOrderByGeneratedAtDesc(
                entryId, version.getId(), "PDF")).thenReturn(Optional.empty());
        when(extractor.extract(entry, TemplateType.DISBURSEMENT)).thenReturn(DocumentData.builder().type(TemplateType.DISBURSEMENT).build());
        when(fileStorageService.readBytes("tpl/disbursement.docx")).thenReturn("corrupt".getBytes());
        when(documentGenerator.generate(any(), eq("DOCX"), any(), eq("PDF"))).thenThrow(new BadRequestException("Corrupt"));

        assertThrows(BadRequestException.class, () -> service.export(identity, entryId, null));
        verify(exportAuditLogRepository).save(argThat(log -> "EXPORT_FAILED".equals(log.getAction())));
    }

    @Test
    void export_e4aReversedEntry_throwsConflict() {
        CashEntry entry = mockEntry(hostId, "OUT", null);
        when(cashEntryRepository.findById(entryId)).thenReturn(Optional.of(entry));
        when(cashEntryRepository.isEntryReversed(hostId, entryId)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.export(identity, entryId, null));
        verifyNoInteractions(exportedDocumentRepository);
    }

    private CashEntry mockEntry(UUID ownerHostId, String direction, String correctionKind) {
        CashEntry entry = mock(CashEntry.class);
        lenient().when(entry.getId()).thenReturn(entryId);
        lenient().when(entry.getHostId()).thenReturn(ownerHostId);
        lenient().when(entry.getDirection()).thenReturn(direction);
        lenient().when(entry.getCorrectionKind()).thenReturn(correctionKind);
        lenient().when(entry.getOccurredAt()).thenReturn(clock.instant());
        return entry;
    }

    private TemplateVersion mockTemplateVersion(UUID ownerHostId, TemplateType type, boolean active) {
        Host host = mock(Host.class);
        lenient().when(host.getId()).thenReturn(ownerHostId);
        DocumentTemplate template = DocumentTemplate.builder()
                .id(UUID.randomUUID())
                .host(host)
                .name("Mẫu " + type.getDisplayName())
                .type(type)
                .isDefault(true)
                .active(active)
                .build();
        String key = type == TemplateType.RECEIPT ? "tpl/receipt.docx" : "tpl/disbursement.docx";
        return TemplateVersion.builder()
                .id(UUID.randomUUID())
                .template(template)
                .versionNo(1)
                .fileKey(key)
                .fileType("DOCX")
                .build();
    }
}
