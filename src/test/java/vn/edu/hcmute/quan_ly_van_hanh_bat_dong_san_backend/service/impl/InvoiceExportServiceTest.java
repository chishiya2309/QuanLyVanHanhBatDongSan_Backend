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
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.DetailRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.PaymentRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceExportService.BatchExportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceExportService.ExportRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceExportServiceTest {

    @Mock private ProvisionalAccess access;
    @Mock private InvoiceQueryRepository invoiceQueryRepository;
    @Mock private InvoiceDraftService invoiceDraftService;
    @Mock private DocumentTemplateRepository documentTemplateRepository;
    @Mock private TemplateVersionRepository templateVersionRepository;
    @Mock private ExportedDocumentRepository exportedDocumentRepository;
    @Mock private DocumentExportAuditLogRepository exportAuditLogRepository;
    @Mock private HostRepository hostRepository;
    @Mock private InvoiceDocumentDataExtractor extractor;
    @Mock private DocumentGenerator documentGenerator;
    @Mock private FileStorageService fileStorageService;
    @Mock private PdfWatermarkService pdfWatermarkService;
    @Mock private PreviewSessionManager previewSessionManager;
    @Mock private PlatformTransactionManager transactionManager;

    private final ObjectMapper json = JsonMapper.builder().build();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-15T10:00:00Z"), ZoneOffset.UTC);
    private InvoiceExportServiceImpl service;

    private final UUID accountId = UUID.randomUUID();
    private final UUID hostId = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new InvoiceExportServiceImpl(
                access, invoiceQueryRepository, invoiceDraftService,
                documentTemplateRepository, templateVersionRepository,
                exportedDocumentRepository, exportAuditLogRepository, hostRepository,
                extractor, documentGenerator, fileStorageService, pdfWatermarkService,
                previewSessionManager, json, clock, transactionManager
        );
    }

    @Test
    void exportSingle_5aReusesCachedExportWhenDebtMatches() {
        Actor host = new Actor(accountId, hostId, null, AccountRole.HOST);
        when(access.require(AccountRole.HOST)).thenReturn(host);
        UUID invoiceId = UUID.randomUUID();
        DetailRow row = mockIssuedRow(invoiceId, "INV-202611-0001", 2_000_000L);
        when(invoiceQueryRepository.findDetail(invoiceId, hostId, null)).thenReturn(Optional.of(row));
        when(invoiceQueryRepository.findPaymentHistory(invoiceId, hostId, null)).thenReturn(List.of());

        TemplateVersion version = mockTemplateVersion(TemplateType.INVOICE, true);
        when(documentTemplateRepository.findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.INVOICE))
                .thenReturn(Optional.of(version.getTemplate()));
        when(templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(version.getTemplate().getId()))
                .thenReturn(Optional.of(version));

        ExportedDocument cached = ExportedDocument.builder()
                .id(UUID.randomUUID())
                .invoiceId(invoiceId)
                .usedVersion(version)
                .format("PDF")
                .fileName("INV-202611-0001_P101_2026-11.pdf")
                .fileKey("exported_docs/invoices/cached.pdf")
                .fileSize(1234L)
                .dataSnapshot("{\"values\":{\"_paid_amount_raw\":\"0\",\"_remaining_raw\":\"2000000\",\"_payment_status_code\":\"UNPAID\"}}")
                .generatedAt(clock.instant())
                .build();
        when(exportedDocumentRepository.findFirstByInvoiceIdAndUsedVersion_IdAndFormatIgnoreCaseOrderByGeneratedAtDesc(
                invoiceId, version.getId(), "PDF")).thenReturn(Optional.of(cached));
        when(fileStorageService.readBytes("exported_docs/invoices/cached.pdf")).thenReturn(new byte[]{1, 2, 3});

        var result = service.exportSingle(AccountRole.HOST, invoiceId, new ExportRequest(null, "PDF"));

        assertTrue(result.reusedFromCache());
        assertEquals(cached.getId(), result.documentId());
        verify(documentGenerator, never()).generate(any(), any(), any(), any());
        ArgumentCaptor<DocumentExportAuditLog> auditCap = ArgumentCaptor.forClass(DocumentExportAuditLog.class);
        verify(exportAuditLogRepository).save(auditCap.capture());
        assertEquals("REUSE_CACHED", auditCap.getValue().getAction());
    }

    @Test
    void exportSingle_reRendersWhenPaymentChangedSinceLastExport() {
        Actor host = new Actor(accountId, hostId, null, AccountRole.HOST);
        when(access.require(AccountRole.HOST)).thenReturn(host);
        UUID invoiceId = UUID.randomUUID();
        DetailRow row = mockIssuedRow(invoiceId, "INV-202611-0001", 2_000_000L);
        when(invoiceQueryRepository.findDetail(invoiceId, hostId, null)).thenReturn(Optional.of(row));

        PaymentRow pay = mock(PaymentRow.class);
        when(pay.getStatus()).thenReturn("CONFIRMED");
        when(pay.getAmount()).thenReturn(new BigDecimal("500000"));
        when(invoiceQueryRepository.findPaymentHistory(invoiceId, hostId, null)).thenReturn(List.of(pay));

        TemplateVersion version = mockTemplateVersion(TemplateType.INVOICE, true);
        when(documentTemplateRepository.findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.INVOICE))
                .thenReturn(Optional.of(version.getTemplate()));
        when(templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(version.getTemplate().getId()))
                .thenReturn(Optional.of(version));

        ExportedDocument staleCache = ExportedDocument.builder()
                .id(UUID.randomUUID())
                .invoiceId(invoiceId)
                .usedVersion(version)
                .format("PDF")
                .dataSnapshot("{\"values\":{\"_paid_amount_raw\":\"0\",\"_remaining_raw\":\"2000000\",\"_payment_status_code\":\"UNPAID\"}}")
                .build();
        when(exportedDocumentRepository.findFirstByInvoiceIdAndUsedVersion_IdAndFormatIgnoreCaseOrderByGeneratedAtDesc(
                invoiceId, version.getId(), "PDF")).thenReturn(Optional.of(staleCache));

        DocumentData data = DocumentData.builder()
                .type(TemplateType.INVOICE)
                .values(Map.of("_paid_amount_raw", "500000", "_remaining_raw", "1500000", "_payment_status_code", "PARTIALLY_PAID"))
                .build();
        when(extractor.extractFromIssued(eq(hostId), eq(row), any(), eq(new BigDecimal("500000")), eq(true)))
                .thenReturn(data);
        when(fileStorageService.readBytes(version.getFileKey())).thenReturn(new byte[]{1, 2});
        when(documentGenerator.generate(any(), eq("DOCX"), eq(data), eq("PDF"))).thenReturn(new byte[]{9, 8, 7});
        when(fileStorageService.store(any(), anyString(), anyString()))
                .thenReturn(new FileStorageService.StoredFile("new.pdf", "key-new", "/files/new", 3L));
        when(hostRepository.getReferenceById(hostId)).thenReturn(mock(Host.class));
        when(exportedDocumentRepository.save(any())).thenAnswer(inv -> {
            ExportedDocument d = inv.getArgument(0);
            d.setId(UUID.randomUUID());
            return d;
        });

        var result = service.exportSingle(AccountRole.HOST, invoiceId, new ExportRequest(null, "PDF"));

        assertFalse(result.reusedFromCache());
        verify(documentGenerator).generate(any(), eq("DOCX"), eq(data), eq("PDF"));
        verify(exportedDocumentRepository).save(any());
    }

    @Test
    void exportSingle_customerDocxRejected403AndDraftReturns404E1bAndCrossTenant403E1a() {
        Actor customer = new Actor(accountId, hostId, customerId, AccountRole.CUSTOMER);
        when(access.require(AccountRole.CUSTOMER)).thenReturn(customer);
        UUID invoiceId = UUID.randomUUID();

        var docxEx = assertThrows(ResponseStatusException.class,
                () -> service.exportSingle(AccountRole.CUSTOMER, invoiceId, new ExportRequest(null, "DOCX")));
        assertEquals(HttpStatus.FORBIDDEN, docxEx.getStatusCode());

        // E1b: Customer accessing DRAFT -> 404 without security audit
        when(invoiceQueryRepository.findDetail(invoiceId, hostId, customerId)).thenReturn(Optional.empty());
        when(invoiceQueryRepository.findLifecycleById(invoiceId)).thenReturn(Optional.of("DRAFT"));
        var draftEx = assertThrows(ResponseStatusException.class,
                () -> service.exportSingle(AccountRole.CUSTOMER, invoiceId, new ExportRequest(null, "PDF")));
        assertEquals(HttpStatus.NOT_FOUND, draftEx.getStatusCode());
        verify(invoiceQueryRepository, never()).insertSecurityAudit(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());

        // E1a: Cross-tenant ISSUED -> 403 + security audit
        when(invoiceQueryRepository.findLifecycleById(invoiceId)).thenReturn(Optional.of("ISSUED"));
        var forbiddenEx = assertThrows(ResponseStatusException.class,
                () -> service.exportSingle(AccountRole.CUSTOMER, invoiceId, new ExportRequest(null, "PDF")));
        assertEquals(HttpStatus.FORBIDDEN, forbiddenEx.getStatusCode());
        verify(invoiceQueryRepository).insertSecurityAudit(any(), eq(accountId), eq("CUSTOMER"), eq(hostId), eq(customerId),
                eq("INVOICE_EXPORT"), eq(invoiceId), eq("INVOICE_EXPORT_DENIED"), anyString(), eq(clock.instant()));
    }

    @Test
    void exportSingle_e3aMissingTemplateThrowsUnprocessableEntity() {
        Actor host = new Actor(accountId, hostId, null, AccountRole.HOST);
        when(access.require(AccountRole.HOST)).thenReturn(host);
        UUID invoiceId = UUID.randomUUID();
        DetailRow row = mockIssuedRow(invoiceId, "INV-001", 1_000_000L);
        when(invoiceQueryRepository.findDetail(invoiceId, hostId, null)).thenReturn(Optional.of(row));
        when(documentTemplateRepository.findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.INVOICE))
                .thenReturn(Optional.empty());
        when(documentTemplateRepository.findFiltered(hostId, TemplateType.INVOICE, true, null))
                .thenReturn(List.of());

        var ex = assertThrows(ResponseStatusException.class,
                () -> service.exportSingle(AccountRole.HOST, invoiceId, new ExportRequest(null, "PDF")));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Chưa thiết lập mẫu biểu hóa đơn hợp lệ"));
    }

    @Test
    void preview_4aDraftStampsVietnameseWatermarkWithoutPersistingExportedDocument() {
        Actor host = new Actor(accountId, hostId, null, AccountRole.HOST);
        when(access.require(AccountRole.HOST)).thenReturn(host);
        UUID invoiceId = UUID.randomUUID();

        DetailRow draftRow = mock(DetailRow.class);
        when(draftRow.getLifecycle()).thenReturn("DRAFT");
        when(invoiceQueryRepository.findDetail(invoiceId, hostId, null)).thenReturn(Optional.of(draftRow));
        when(invoiceQueryRepository.findPaymentHistory(invoiceId, hostId, null)).thenReturn(List.of());

        TemplateVersion version = mockTemplateVersion(TemplateType.INVOICE, true);
        when(documentTemplateRepository.findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.INVOICE))
                .thenReturn(Optional.of(version.getTemplate()));
        when(templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(version.getTemplate().getId()))
                .thenReturn(Optional.of(version));

        InvoiceDraftService.Review review = mock(InvoiceDraftService.Review.class);
        when(invoiceDraftService.review(invoiceId)).thenReturn(review);
        DocumentData draftData = DocumentData.builder().type(TemplateType.INVOICE).build();
        when(extractor.extractFromDraft(hostId, draftRow, review, BigDecimal.ZERO)).thenReturn(draftData);
        when(fileStorageService.readBytes(version.getFileKey())).thenReturn(new byte[]{1, 2});
        when(documentGenerator.generate(any(), eq("DOCX"), eq(draftData), eq("PDF"))).thenReturn(new byte[]{5, 6});
        when(pdfWatermarkService.addWatermark(any(), contains("BẢN NHÁP / DRAFT"))).thenReturn(new byte[]{7, 8});
        when(previewSessionManager.createSession(any(), eq(hostId), anyString(), eq(version.getId()), eq(1)))
                .thenReturn(DocumentPreviewResponse.builder().previewToken("tok-1").build());

        var res = service.preview(invoiceId, null);

        assertEquals("tok-1", res.getPreviewToken());
        assertEquals("/api/v1/invoices/host/preview/tok-1", res.getPreviewUrl());
        verify(exportedDocumentRepository, never()).save(any());
        verify(pdfWatermarkService).addWatermark(any(), eq("BẢN NHÁP / DRAFT - CHƯA CÓ GIÁ TRỊ PHÁP LÝ & THANH TOÁN"));
    }

    @Test
    void exportBatchZip_2aSkipsDraftIntoFailuresAndPackagesValidInvoicesIntoZip() {
        Actor host = new Actor(accountId, hostId, null, AccountRole.HOST);
        when(access.require(AccountRole.HOST)).thenReturn(host);
        UUID issuedId = UUID.randomUUID();
        UUID draftId = UUID.randomUUID();

        DetailRow issuedRow = mockIssuedRow(issuedId, "INV-1", 1_000_000L);
        DetailRow draftRow = mock(DetailRow.class);
        when(draftRow.getLifecycle()).thenReturn("DRAFT");
        when(draftRow.getNumber()).thenReturn(null);

        when(invoiceQueryRepository.findDetail(issuedId, hostId, null)).thenReturn(Optional.of(issuedRow));
        when(invoiceQueryRepository.findDetail(draftId, hostId, null)).thenReturn(Optional.of(draftRow));
        when(invoiceQueryRepository.findPaymentHistory(issuedId, hostId, null)).thenReturn(List.of());

        TemplateVersion version = mockTemplateVersion(TemplateType.INVOICE, true);
        when(documentTemplateRepository.findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.INVOICE))
                .thenReturn(Optional.of(version.getTemplate()));
        when(templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(version.getTemplate().getId()))
                .thenReturn(Optional.of(version));

        UUID docId = UUID.randomUUID();
        ExportedDocument cached = ExportedDocument.builder()
                .id(docId)
                .invoiceId(issuedId)
                .usedVersion(version)
                .format("PDF")
                .fileName("INV-1_P101_2026-11.pdf")
                .fileKey("exported_docs/invoices/inv1.pdf")
                .fileSize(4L)
                .dataSnapshot("{\"values\":{\"_paid_amount_raw\":\"0\",\"_remaining_raw\":\"1000000\",\"_payment_status_code\":\"UNPAID\"}}")
                .generatedAt(clock.instant())
                .build();
        when(exportedDocumentRepository.findFirstByInvoiceIdAndUsedVersion_IdAndFormatIgnoreCaseOrderByGeneratedAtDesc(
                issuedId, version.getId(), "PDF")).thenReturn(Optional.of(cached));
        when(exportedDocumentRepository.findById(docId)).thenReturn(Optional.of(cached));
        when(fileStorageService.readBytes("exported_docs/invoices/inv1.pdf")).thenReturn(new byte[]{1, 2, 3, 4});
        when(fileStorageService.store(any(), startsWith("HoaDon_HangLoat_"), anyString()))
                .thenReturn(new FileStorageService.StoredFile("batch.zip", "exported_docs/batch/" + hostId + "/batch.zip", "/zip", 100L));

        var batchRes = service.exportBatchZip(new BatchExportRequest(List.of(issuedId, draftId), null));

        assertEquals(2, batchRes.totalRequested());
        assertEquals(1, batchRes.successCount());
        assertEquals(1, batchRes.failedCount());
        assertEquals(draftId, batchRes.failures().get(0).invoiceId());
    }

    private DetailRow mockIssuedRow(UUID id, String number, long total) {
        DetailRow row = mock(DetailRow.class);
        lenient().when(row.getId()).thenReturn(id);
        lenient().when(row.getLifecycle()).thenReturn("ISSUED");
        lenient().when(row.getNumber()).thenReturn(number);
        lenient().when(row.getRoomCode()).thenReturn("P101");
        lenient().when(row.getFromDate()).thenReturn(LocalDate.of(2026, 11, 1));
        lenient().when(row.getSnapshot()).thenReturn("{\"invoiceNumber\":\"" + number + "\",\"total\":" + total + ",\"lines\":[]}");
        return row;
    }

    private TemplateVersion mockTemplateVersion(TemplateType type, boolean active) {
        DocumentTemplate tpl = DocumentTemplate.builder()
                .id(UUID.randomUUID())
                .name("Mẫu hóa đơn chuẩn")
                .type(type)
                .active(active)
                .isDefault(true)
                .build();
        return TemplateVersion.builder()
                .id(UUID.randomUUID())
                .template(tpl)
                .versionNo(1)
                .fileKey("templates/inv.docx")
                .fileType("DOCX")
                .build();
    }
}
