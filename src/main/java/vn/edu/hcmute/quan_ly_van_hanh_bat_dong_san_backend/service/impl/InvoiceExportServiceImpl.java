package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.DetailRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository.PaymentRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
@Slf4j
public class InvoiceExportServiceImpl implements InvoiceExportService {

    private static final int MAX_BATCH_SIZE = 50;
    private static final String DRAFT_WATERMARK_TEXT = "BẢN NHÁP / DRAFT - CHƯA CÓ GIÁ TRỊ PHÁP LÝ & THANH TOÁN";
    private static final String MSG_FORBIDDEN = "Bạn không có quyền xuất hóa đơn này";
    private static final String MSG_NOT_FOUND = "Hóa đơn không tồn tại hoặc chưa được phát hành";
    private static final String MSG_NO_TEMPLATE = "Chưa thiết lập mẫu biểu hóa đơn hợp lệ. Vui lòng kiểm tra cấu hình mẫu biểu trước khi xuất";
    private static final String MSG_RENDER_FAILED = "Không thể kết xuất tài liệu do mẫu biểu bị lỗi cấu trúc hoặc thiếu dữ liệu hóa đơn. Vui lòng kiểm tra lại mẫu biểu";

    private static final DateTimeFormatter PERIOD_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final ProvisionalAccess access;
    private final InvoiceQueryRepository invoiceQueryRepository;
    private final InvoiceDraftService invoiceDraftService;
    private final DocumentTemplateRepository documentTemplateRepository;
    private final TemplateVersionRepository templateVersionRepository;
    private final ExportedDocumentRepository exportedDocumentRepository;
    private final DocumentExportAuditLogRepository exportAuditLogRepository;
    private final HostRepository hostRepository;
    private final InvoiceDocumentDataExtractor extractor;
    private final DocumentGenerator documentGenerator;
    private final FileStorageService fileStorageService;
    private final PdfWatermarkService pdfWatermarkService;
    private final PreviewSessionManager previewSessionManager;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TransactionTemplate auditTx;

    public InvoiceExportServiceImpl(ProvisionalAccess access,
                                    InvoiceQueryRepository invoiceQueryRepository,
                                    InvoiceDraftService invoiceDraftService,
                                    DocumentTemplateRepository documentTemplateRepository,
                                    TemplateVersionRepository templateVersionRepository,
                                    ExportedDocumentRepository exportedDocumentRepository,
                                    DocumentExportAuditLogRepository exportAuditLogRepository,
                                    HostRepository hostRepository,
                                    InvoiceDocumentDataExtractor extractor,
                                    DocumentGenerator documentGenerator,
                                    FileStorageService fileStorageService,
                                    PdfWatermarkService pdfWatermarkService,
                                    PreviewSessionManager previewSessionManager,
                                    ObjectMapper objectMapper,
                                    Clock clock,
                                    PlatformTransactionManager transactionManager) {
        this.access = access;
        this.invoiceQueryRepository = invoiceQueryRepository;
        this.invoiceDraftService = invoiceDraftService;
        this.documentTemplateRepository = documentTemplateRepository;
        this.templateVersionRepository = templateVersionRepository;
        this.exportedDocumentRepository = exportedDocumentRepository;
        this.exportAuditLogRepository = exportAuditLogRepository;
        this.hostRepository = hostRepository;
        this.extractor = extractor;
        this.documentGenerator = documentGenerator;
        this.fileStorageService = fileStorageService;
        this.pdfWatermarkService = pdfWatermarkService;
        this.previewSessionManager = previewSessionManager;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.auditTx = new TransactionTemplate(transactionManager);
        this.auditTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    @Override
    public ExportResult exportSingle(AccountRole role, UUID invoiceId, ExportRequest request) {
        Actor actor = access.require(role);

        String requestedFormat = request != null && request.format() != null && !request.format().isBlank()
                ? request.format().trim().toUpperCase(Locale.ROOT)
                : "PDF";
        UUID requestedVersionId = request != null ? request.templateVersionId() : null;

        if (role == AccountRole.CUSTOMER) {
            if (!"PDF".equals(requestedFormat)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Khách thuê chỉ được phép xuất hóa đơn định dạng PDF.");
            }
            requestedVersionId = null; // 1a2/1a3: Customer always uses Host's default active INVOICE template
        } else if (!"PDF".equals(requestedFormat) && !"DOCX".equals(requestedFormat)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Định dạng xuất không hợp lệ. Chỉ hỗ trợ PDF hoặc DOCX.");
        }

        DetailRow row = loadScopedInvoice(role, actor, invoiceId);
        if (!"ISSUED".equals(row.getLifecycle())) {
            if (role == AccountRole.CUSTOMER) {
                throw notFound();
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Hóa đơn bản nháp không thể xuất chính thức. Vui lòng sử dụng Xem trước bản in.");
        }

        TemplateVersion version = resolveInvoiceTemplateVersion(actor.hostId(), requestedVersionId);
        return exportSingleInternal(actor, role, row, version, requestedFormat);
    }

    @Transactional
    @Override
    public DocumentPreviewResponse preview(UUID invoiceId, UUID templateVersionId) {
        Actor actor = access.require(AccountRole.HOST);
        DetailRow row = loadScopedInvoice(AccountRole.HOST, actor, invoiceId);
        TemplateVersion version = resolveInvoiceTemplateVersion(actor.hostId(), templateVersionId);

        List<PaymentRow> payments = invoiceQueryRepository.findPaymentHistory(invoiceId, actor.hostId(), null);
        BigDecimal paid = InvoiceDocumentDataExtractor.sumConfirmedPayments(payments);

        DocumentData data;
        boolean isDraft = !"ISSUED".equals(row.getLifecycle());
        if (isDraft) {
            InvoiceDraftService.Review review = invoiceDraftService.review(invoiceId);
            data = extractor.extractFromDraft(actor.hostId(), row, review, paid);
        } else {
            InvoiceIssuanceService.Snapshot snapshot = parseSnapshot(row.getSnapshot());
            data = extractor.extractFromIssued(actor.hostId(), row, snapshot, paid, false);
        }

        byte[] pdfBytes = renderDocument(version, data, "PDF");
        String watermarkText = isDraft
                ? DRAFT_WATERMARK_TEXT
                : "BẢN XEM TRƯỚC / PREVIEW";
        byte[] watermarked = pdfWatermarkService.addWatermark(pdfBytes, watermarkText);

        DocumentPreviewResponse preview = previewSessionManager.createSession(
                watermarked, actor.hostId(), version.getTemplate().getName(), version.getId(), version.getVersionNo());
        String hostPreviewUrl = "/api/v1/invoices/host/preview/" + preview.getPreviewToken();
        preview.setPreviewUrl(hostPreviewUrl);

        recordExportAudit(actor, AccountRole.HOST, invoiceId, null, version.getId(),
                isDraft ? "PREVIEW_DRAFT" : "PREVIEW_ISSUED", "PDF", "Xem trước bản in hóa đơn");

        return preview;
    }

    @Transactional(readOnly = true)
    @Override
    public byte[] streamPreview(String previewToken) {
        Actor actor = access.require(AccountRole.HOST);
        return previewSessionManager.getPdfBytes(previewToken, actor.hostId());
    }

    @Transactional
    @Override
    public BatchExportResult exportBatchZip(BatchExportRequest request) {
        Actor actor = access.require(AccountRole.HOST);
        if (request == null || request.invoiceIds() == null || request.invoiceIds().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Danh sách hóa đơn cần xuất không được để trống.");
        }
        List<UUID> distinctIds = request.invoiceIds().stream().distinct().toList();
        if (distinctIds.size() > MAX_BATCH_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ hỗ trợ xuất hàng loạt tối đa " + MAX_BATCH_SIZE + " hóa đơn mỗi lần.");
        }

        TemplateVersion version = resolveInvoiceTemplateVersion(actor.hostId(), request.templateVersionId());
        List<BatchFailureItem> failures = new ArrayList<>();
        Set<String> usedEntryNames = new HashSet<>();
        int successCount = 0;

        byte[] zipBytes;
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos)) {

            for (UUID invoiceId : distinctIds) {
                try {
                    DetailRow row = invoiceQueryRepository.findDetail(invoiceId, actor.hostId(), null).orElse(null);
                    if (row == null) {
                        failures.add(new BatchFailureItem(invoiceId, null, MSG_FORBIDDEN));
                        continue;
                    }
                    if (!"ISSUED".equals(row.getLifecycle())) {
                        failures.add(new BatchFailureItem(invoiceId, row.getNumber(), "Hóa đơn đang ở trạng thái bản nháp, không thuộc phạm vi xuất hàng loạt."));
                        continue;
                    }

                    ExportResult single = exportSingleInternal(actor, AccountRole.HOST, row, version, "PDF");
                    byte[] pdfBytes = fileStorageService.readBytes(
                            exportedDocumentRepository.findById(single.documentId())
                                    .orElseThrow().getFileKey());

                    String entryName = deduplicateZipEntryName(single.fileName(), usedEntryNames);
                    zos.putNextEntry(new ZipEntry(entryName));
                    zos.write(pdfBytes);
                    zos.closeEntry();
                    successCount++;
                } catch (ResponseStatusException rse) {
                    failures.add(new BatchFailureItem(invoiceId, null, rse.getReason()));
                } catch (RuntimeException ex) {
                    log.warn("Batch export failed locally for invoice {}", invoiceId, ex);
                    failures.add(new BatchFailureItem(invoiceId, null, MSG_RENDER_FAILED));
                }
            }

            if (successCount == 0) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Không có hóa đơn hợp lệ nào được kết xuất thành công trong lô.");
            }
            zos.finish();
            zipBytes = baos.toByteArray();
        } catch (IOException ioEx) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Không thể nén tệp ZIP hóa đơn.", ioEx);
        }

        String zipFileName = "HoaDon_HangLoat_" + clock.instant().toEpochMilli() + ".zip";
        FileStorageService.StoredFile storedZip = fileStorageService.store(zipBytes, zipFileName, "exported_docs/batch/" + actor.hostId());

        recordExportAudit(actor, AccountRole.HOST, null, null, version.getId(),
                "EXPORT_BATCH", "ZIP", "Xuất hàng loạt " + successCount + "/" + distinctIds.size() + " hóa đơn");

        return new BatchExportResult(
                storedZip.fileKey(),
                zipFileName,
                storedZip.fileSize(),
                "/api/v1/invoices/host/export/batch/download?key=" + storedZip.fileKey(),
                distinctIds.size(),
                successCount,
                failures.size(),
                failures,
                clock.instant()
        );
    }

    @Transactional
    @Override
    public DownloadPayload downloadExportedDocument(AccountRole role, UUID documentId) {
        Actor actor = access.require(role);
        ExportedDocument doc = exportedDocumentRepository.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chứng từ xuất không tồn tại."));

        if (doc.getInvoiceId() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Chứng từ không thuộc loại hóa đơn.");
        }

        if (!doc.getHost().getId().equals(actor.hostId())) {
            denyWithSecurityAudit(role, actor, doc.getInvoiceId());
        }

        if (role == AccountRole.CUSTOMER) {
            DetailRow row = invoiceQueryRepository.findDetail(doc.getInvoiceId(), actor.hostId(), actor.customerId()).orElse(null);
            if (row == null) {
                denyWithSecurityAudit(role, actor, doc.getInvoiceId());
            }
            if (!"ISSUED".equals(row.getLifecycle())) {
                throw notFound();
            }
        }

        byte[] bytes = fileStorageService.readBytes(doc.getFileKey());
        recordExportAudit(actor, role, doc.getInvoiceId(), doc.getId(), doc.getUsedVersion().getId(),
                "DOWNLOAD", doc.getFormat(), "Tải xuống tệp hóa đơn");

        String contentType = "DOCX".equalsIgnoreCase(doc.getFormat())
                ? "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                : "application/pdf";
        return new DownloadPayload(doc.getFileName(), contentType, bytes);
    }

    @Transactional(readOnly = true)
    @Override
    public DownloadPayload downloadBatchZip(String batchKey) {
        Actor actor = access.require(AccountRole.HOST);
        String expectedPrefix = "exported_docs/batch/" + actor.hostId() + "/";
        if (batchKey == null || !batchKey.startsWith(expectedPrefix) || batchKey.contains("..")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, MSG_FORBIDDEN);
        }
        byte[] bytes = fileStorageService.readBytes(batchKey);
        String fileName = batchKey.substring(batchKey.lastIndexOf('/') + 1);
        return new DownloadPayload(fileName, "application/zip", bytes);
    }

    private ExportResult exportSingleInternal(Actor actor,
                                              AccountRole role,
                                              DetailRow row,
                                              TemplateVersion version,
                                              String format) {
        UUID invoiceId = row.getId();
        List<PaymentRow> payments = invoiceQueryRepository.findPaymentHistory(invoiceId, actor.hostId(), actor.customerId());
        BigDecimal paid = InvoiceDocumentDataExtractor.sumConfirmedPayments(payments);
        InvoiceIssuanceService.Snapshot snapshot = parseSnapshot(row.getSnapshot());

        if (snapshot == null || snapshot.total() < 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, MSG_RENDER_FAILED);
        }

        BigDecimal total = BigDecimal.valueOf(snapshot.total());
        BigDecimal remaining = total.subtract(paid).max(BigDecimal.ZERO);
        String currentStatusCode = InvoiceDocumentDataExtractor.resolvePaymentStatusCode(total, paid, remaining);

        // 5a: Check reusable cached export matching invoiceId, templateVersionId, format, valid file, and exact payment state
        Optional<ExportedDocument> cachedOpt = exportedDocumentRepository
                .findFirstByInvoiceIdAndUsedVersion_IdAndFormatIgnoreCaseOrderByGeneratedAtDesc(
                        invoiceId, version.getId(), format);
        if (cachedOpt.isPresent()) {
            ExportedDocument cached = cachedOpt.get();
            if (matchesPaymentState(cached.getDataSnapshot(), paid, remaining, currentStatusCode)
                    && isFileReadable(cached.getFileKey())) {
                recordExportAudit(actor, role, invoiceId, cached.getId(), version.getId(),
                        "REUSE_CACHED", format, "Tái sử dụng bản xuất hóa đơn đã lưu");
                return toResult(cached, snapshot.invoiceNumber(), role, true);
            }
        }

        // UC78 Steps 4-8
        DocumentData data = extractor.extractFromIssued(actor.hostId(), row, snapshot, paid, true);
        byte[] generatedBytes = renderDocument(version, data, format);

        String normalizedFileName = buildNormalizedFileName(snapshot.invoiceNumber(), row.getRoomCode(), row.getFromDate(), format);
        FileStorageService.StoredFile stored = fileStorageService.store(generatedBytes, normalizedFileName, "exported_docs/invoices/" + actor.hostId());

        String snapshotJson;
        try {
            snapshotJson = objectMapper.writeValueAsString(data);
        } catch (Exception ex) {
            log.warn("Failed to serialize DocumentData snapshot for invoice {}", invoiceId, ex);
            snapshotJson = "{}";
        }

        Host hostRef = hostRepository.getReferenceById(actor.hostId());
        ExportedDocument exported = ExportedDocument.builder()
                .host(hostRef)
                .usedVersion(version)
                .invoiceId(invoiceId)
                .format(format)
                .fileName(normalizedFileName)
                .fileKey(stored.fileKey())
                .fileUrl(stored.fileUrl())
                .fileSize(stored.fileSize())
                .dataSnapshot(snapshotJson)
                .build();

        ExportedDocument saved = exportedDocumentRepository.save(exported);
        recordExportAudit(actor, role, invoiceId, saved.getId(), version.getId(),
                "EXPORT_SINGLE", format, "Kết xuất hóa đơn mới từ mẫu " + version.getTemplate().getName());

        return toResult(saved, snapshot.invoiceNumber(), role, false);
    }

    private DetailRow loadScopedInvoice(AccountRole role, Actor actor, UUID invoiceId) {
        DetailRow row = invoiceQueryRepository.findDetail(invoiceId, actor.hostId(), actor.customerId()).orElse(null);
        if (row != null) {
            return row;
        }
        String existingLifecycle = invoiceQueryRepository.findLifecycleById(invoiceId).orElse(null);
        if (existingLifecycle == null || (role == AccountRole.CUSTOMER && !"ISSUED".equals(existingLifecycle))) {
            throw notFound();
        }
        denyWithSecurityAudit(role, actor, invoiceId);
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, MSG_FORBIDDEN);
    }

    private void denyWithSecurityAudit(AccountRole role, Actor actor, UUID invoiceId) {
        log.warn("SECURITY_AUDIT invoice_export_denied actorAccountId={} role={} hostId={} customerId={} invoiceId={}",
                actor.accountId(), role, actor.hostId(), actor.customerId(), invoiceId);
        try {
            auditTx.executeWithoutResult(tx -> invoiceQueryRepository.insertSecurityAudit(
                    UUID.randomUUID(),
                    actor.accountId(),
                    role.name(),
                    actor.hostId(),
                    actor.customerId(),
                    "INVOICE_EXPORT",
                    invoiceId,
                    "INVOICE_EXPORT_DENIED",
                    MSG_FORBIDDEN,
                    clock.instant()
            ));
        } catch (RuntimeException auditEx) {
            log.warn("Failed to persist security audit log for invoice export {}", invoiceId, auditEx);
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, MSG_FORBIDDEN);
    }

    private TemplateVersion resolveInvoiceTemplateVersion(UUID hostId, UUID requestedVersionId) {
        if (requestedVersionId != null) {
            TemplateVersion version = templateVersionRepository.findByIdAndTemplate_Host_Id(requestedVersionId, hostId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, MSG_NO_TEMPLATE));
            DocumentTemplate tpl = version.getTemplate();
            if (tpl.getType() != TemplateType.INVOICE || !tpl.isActive()) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Mẫu biểu được chọn không phải mẫu hóa đơn đang hoạt động.");
            }
            return version;
        }

        DocumentTemplate defaultTemplate = documentTemplateRepository
                .findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, TemplateType.INVOICE)
                .orElseGet(() -> documentTemplateRepository
                        .findFiltered(hostId, TemplateType.INVOICE, true, null)
                        .stream().findFirst().orElse(null));

        if (defaultTemplate == null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, MSG_NO_TEMPLATE);
        }

        return templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(defaultTemplate.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, MSG_NO_TEMPLATE));
    }

    private byte[] renderDocument(TemplateVersion version, DocumentData data, String format) {
        try {
            byte[] templateBytes = fileStorageService.readBytes(version.getFileKey());
            return documentGenerator.generate(templateBytes, version.getFileType(), data, format);
        } catch (ResponseStatusException rse) {
            throw rse;
        } catch (RuntimeException ex) {
            log.error("Document rendering failed for templateVersion={}: {}", version.getId(), ex.getMessage(), ex);
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, MSG_RENDER_FAILED, ex);
        }
    }

    private boolean matchesPaymentState(String dataSnapshotJson,
                                        BigDecimal paid,
                                        BigDecimal remaining,
                                        String currentStatusCode) {
        if (dataSnapshotJson == null || dataSnapshotJson.isBlank()) return false;
        try {
            JsonNode root = objectMapper.readTree(dataSnapshotJson);
            JsonNode values = root.path("values");
            String snapPaid = values.path("_paid_amount_raw").asText(null);
            String snapRemaining = values.path("_remaining_raw").asText(null);
            String snapStatus = values.path("_payment_status_code").asText(null);
            if (snapPaid == null || snapRemaining == null || snapStatus == null) {
                return false;
            }
            return new BigDecimal(snapPaid).compareTo(paid) == 0
                    && new BigDecimal(snapRemaining).compareTo(remaining) == 0
                    && currentStatusCode.equals(snapStatus);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private boolean isFileReadable(String fileKey) {
        try {
            byte[] bytes = fileStorageService.readBytes(fileKey);
            return bytes != null && bytes.length > 0;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private void recordExportAudit(Actor actor,
                                   AccountRole role,
                                   UUID invoiceId,
                                   UUID exportedDocumentId,
                                   UUID templateVersionId,
                                   String action,
                                   String format,
                                   String detail) {
        exportAuditLogRepository.save(DocumentExportAuditLog.builder()
                .id(UUID.randomUUID())
                .actorAccountId(actor.accountId())
                .actorRole(role.name())
                .hostId(actor.hostId())
                .customerId(actor.customerId())
                .invoiceId(invoiceId)
                .exportedDocumentId(exportedDocumentId)
                .templateVersionId(templateVersionId)
                .action(action)
                .format(format)
                .detail(detail)
                .createdAt(clock.instant())
                .build());
    }

    private ExportResult toResult(ExportedDocument doc, String invoiceNumber, AccountRole role, boolean reused) {
        String downloadUrl = "/api/v1/invoices/" + role.name().toLowerCase(Locale.ROOT)
                + "/exported-documents/" + doc.getId() + "/download";
        return new ExportResult(
                doc.getId(),
                doc.getInvoiceId(),
                invoiceNumber,
                doc.getUsedVersion().getId(),
                doc.getUsedVersion().getVersionNo(),
                doc.getUsedVersion().getTemplate().getName(),
                doc.getFormat(),
                doc.getFileName(),
                doc.getFileSize(),
                downloadUrl,
                reused,
                doc.getGeneratedAt() != null ? doc.getGeneratedAt() : clock.instant()
        );
    }

    private InvoiceIssuanceService.Snapshot parseSnapshot(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return objectMapper.readValue(raw, InvoiceIssuanceService.Snapshot.class);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String buildNormalizedFileName(String invoiceNumber, String roomCode, LocalDate fromDate, String format) {
        String inv = sanitizeFilePart(invoiceNumber, "INV");
        String room = sanitizeFilePart(roomCode, "ROOM");
        String period = fromDate != null ? PERIOD_FMT.format(fromDate) : "PERIOD";
        String ext = "DOCX".equalsIgnoreCase(format) ? ".docx" : ".pdf";
        return inv + "_" + room + "_" + period + ext;
    }

    private static String sanitizeFilePart(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String cleaned = raw.strip().replaceAll("[^A-Za-z0-9_-]", "_");
        return cleaned.isBlank() ? fallback : cleaned;
    }

    private static String deduplicateZipEntryName(String fileName, Set<String> usedNames) {
        if (usedNames.add(fileName)) return fileName;
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        String ext = dot > 0 ? fileName.substring(dot) : "";
        int i = 2;
        while (!usedNames.add(base + "_" + i + ext)) {
            i++;
        }
        return base + "_" + i + ext;
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, MSG_NOT_FOUND);
    }
}
