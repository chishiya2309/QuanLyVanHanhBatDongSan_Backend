package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashVoucherExportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashVoucherDtos.CashVoucherExportOptionsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashVoucherDtos.CashVoucherExportResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashVoucherDtos.TemplateOptionItem;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashVoucherDtos.VoucherFilePayload;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Slf4j
@Service
public class CashVoucherExportServiceImpl implements CashVoucherExportService {

    private static final String PREVIEW_WATERMARK_TEXT = "BẢN XEM TRƯỚC / PREVIEW";
    private static final String MSG_FORBIDDEN = "Bạn không có quyền xuất chứng từ cho giao dịch này";
    private static final String MSG_REVERSED = "Giao dịch này đã bị đảo ngược, không thể xuất chứng từ thu/chi chính thức";
    private static final String MSG_NO_TEMPLATE = "Chưa thiết lập mẫu biểu tương ứng. Vui lòng kiểm tra cấu hình mẫu biểu trước khi xuất";
    private static final String MSG_RENDER_FAILED = "Tệp mẫu biểu bị lỗi cấu trúc, không thể xuất tài liệu. Vui lòng kiểm tra hoặc cập nhật lại mẫu biểu";
    private static final DateTimeFormatter FILE_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final CashEntryJpaRepository cashEntryRepository;
    private final DocumentTemplateRepository documentTemplateRepository;
    private final TemplateVersionRepository templateVersionRepository;
    private final ExportedDocumentRepository exportedDocumentRepository;
    private final DocumentExportAuditLogRepository exportAuditLogRepository;
    private final HostRepository hostRepository;
    private final CashEntryDocumentDataExtractor extractor;
    private final DocumentGenerator documentGenerator;
    private final FileStorageService fileStorageService;
    private final PdfWatermarkService pdfWatermarkService;
    private final PreviewSessionManager previewSessionManager;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TransactionTemplate auditTx;

    public CashVoucherExportServiceImpl(
            CashEntryJpaRepository cashEntryRepository,
            DocumentTemplateRepository documentTemplateRepository,
            TemplateVersionRepository templateVersionRepository,
            ExportedDocumentRepository exportedDocumentRepository,
            DocumentExportAuditLogRepository exportAuditLogRepository,
            HostRepository hostRepository,
            CashEntryDocumentDataExtractor extractor,
            DocumentGenerator documentGenerator,
            FileStorageService fileStorageService,
            PdfWatermarkService pdfWatermarkService,
            PreviewSessionManager previewSessionManager,
            ObjectMapper objectMapper,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.cashEntryRepository = cashEntryRepository;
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

    @Override
    @Transactional(readOnly = true)
    public CashVoucherExportOptionsResponse getExportOptions(SessionIdentity identity, UUID entryId) {
        CashEntry entry = loadAuthorizedEntry(identity, entryId);
        ensureNotReversed(identity.principal().hostId(), entry);

        TemplateType expectedType = resolveTemplateType(entry.getDirection());
        UUID hostId = identity.principal().hostId();
        List<DocumentTemplate> templates = documentTemplateRepository.findFiltered(hostId, expectedType, true, null);

        List<TemplateOptionItem> options = new ArrayList<>();
        UUID defaultVersionId = null;

        for (DocumentTemplate template : templates) {
            Optional<TemplateVersion> latestOpt = templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(template.getId());
            if (latestOpt.isPresent()) {
                TemplateVersion version = latestOpt.get();
                if (template.isDefault() && defaultVersionId == null) {
                    defaultVersionId = version.getId();
                }
                options.add(new TemplateOptionItem(
                        template.getId(),
                        version.getId(),
                        template.getName(),
                        version.getVersionNo(),
                        template.isDefault()
                ));
            }
        }

        if (defaultVersionId == null && !options.isEmpty()) {
            defaultVersionId = options.getFirst().templateVersionId();
        }

        return new CashVoucherExportOptionsResponse(
                entry.getId(),
                entry.getDirection(),
                expectedType,
                defaultVersionId,
                options,
                List.of("PDF", "DOCX")
        );
    }

    @Override
    @Transactional
    public DocumentPreviewResponse preview(SessionIdentity identity, UUID entryId, CashVoucherExportRequest request) {
        CashEntry entry = loadAuthorizedEntry(identity, entryId);
        UUID hostId = identity.principal().hostId();
        ensureNotReversed(hostId, entry);

        TemplateType expectedType = resolveTemplateType(entry.getDirection());
        UUID requestedVersionId = request != null ? request.templateVersionId() : null;
        TemplateVersion version = resolveTemplateVersion(hostId, expectedType, requestedVersionId);

        DocumentData data = extractor.extract(entry, expectedType);
        byte[] pdfBytes = renderDocument(identity, entryId, version, data, "PDF");
        byte[] watermarked = pdfWatermarkService.addWatermark(pdfBytes, PREVIEW_WATERMARK_TEXT);

        DocumentPreviewResponse preview = previewSessionManager.createSession(
                watermarked,
                hostId,
                version.getTemplate().getName(),
                version.getId(),
                version.getVersionNo()
        );

        recordAudit(identity, entryId, null, version.getId(), "PREVIEW", "PDF",
                "Xem trước chứng từ " + expectedType.getDisplayName());
        return preview;
    }

    @Override
    @Transactional
    public CashVoucherExportResponse export(SessionIdentity identity, UUID entryId, CashVoucherExportRequest request) {
        CashEntry entry = loadAuthorizedEntry(identity, entryId);
        UUID hostId = identity.principal().hostId();
        ensureNotReversed(hostId, entry);

        String format = normalizeFormat(request != null ? request.format() : null);
        TemplateType expectedType = resolveTemplateType(entry.getDirection());
        UUID requestedVersionId = request != null ? request.templateVersionId() : null;
        TemplateVersion version = resolveTemplateVersion(hostId, expectedType, requestedVersionId);

        // 4a. Cache hit check when entry is not reversed and same version + format exists
        Optional<ExportedDocument> cachedOpt = exportedDocumentRepository
                .findFirstByEntryIdAndUsedVersion_IdAndFormatIgnoreCaseOrderByGeneratedAtDesc(
                        entryId, version.getId(), format);
        if (cachedOpt.isPresent()) {
            ExportedDocument cached = cachedOpt.get();
            if (isStoredFileReadable(cached.getFileKey())) {
                recordAudit(identity, entryId, cached.getId(), version.getId(), "EXPORT_CACHE_HIT", format,
                        "Tái sử dụng chứng từ đã xuất trước đó");
                return toResponse(cached, expectedType, true);
            }
        }

        DocumentData data = extractor.extract(entry, expectedType);
        byte[] renderedBytes = renderDocument(identity, entryId, version, data, format);

        String fileName = buildFileName(entry, expectedType, format);
        FileStorageService.StoredFile stored = fileStorageService.store(
                renderedBytes, fileName, "exported_docs/vouchers/" + hostId);

        Host hostRef = hostRepository.getReferenceById(hostId);
        ExportedDocument saved = exportedDocumentRepository.save(ExportedDocument.builder()
                .host(hostRef)
                .usedVersion(version)
                .entryId(entryId)
                .fileUrl(stored.fileUrl())
                .fileKey(stored.fileKey())
                .fileName(fileName)
                .format(format)
                .fileSize(stored.fileSize())
                .dataSnapshot(serializeSnapshot(data))
                .build());

        recordAudit(identity, entryId, saved.getId(), version.getId(), "EXPORT_CREATED", format,
                "Xuất chính thức " + expectedType.getDisplayName());

        return toResponse(saved, expectedType, false);
    }

    @Override
    @Transactional(readOnly = true)
    public VoucherFilePayload download(SessionIdentity identity, UUID documentId, boolean inline) {
        UUID hostId = identity.principal().hostId();
        ExportedDocument doc = exportedDocumentRepository.findByIdAndHost_Id(documentId, hostId)
                .orElseThrow(() -> {
                    recordAudit(identity, null, documentId, null, "EXPORT_DENIED_FORBIDDEN", "PDF",
                            "Truy cập trái phép tệp chứng từ không thuộc Host");
                    return new FundingFailure(HttpStatus.FORBIDDEN, "FORBIDDEN", MSG_FORBIDDEN);
                });

        if (doc.getEntryId() != null) {
            CashEntry entry = cashEntryRepository.findByIdAndHostId(doc.getEntryId(), hostId).orElse(null);
            if (entry != null) {
                ensureNotReversed(hostId, entry);
            }
        }

        byte[] bytes = fileStorageService.readBytes(doc.getFileKey());
        String contentType = "DOCX".equalsIgnoreCase(doc.getFormat())
                ? "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                : "application/pdf";

        return new VoucherFilePayload(bytes, doc.getFileName(), contentType, doc.getFileSize());
    }

    private CashEntry loadAuthorizedEntry(SessionIdentity identity, UUID entryId) {
        UUID hostId = identity.principal().hostId();
        Optional<CashEntry> entryOpt = cashEntryRepository.findById(entryId);
        if (entryOpt.isEmpty() || !Objects.equals(entryOpt.get().getHostId(), hostId)) {
            recordAudit(identity, entryId, null, null, "EXPORT_DENIED_FORBIDDEN", "PDF",
                    "Cố gắng truy cập giao dịch không tồn tại hoặc ngoài phạm vi Host");
            throw new FundingFailure(HttpStatus.FORBIDDEN, "FORBIDDEN", MSG_FORBIDDEN);
        }
        return entryOpt.get();
    }

    private void ensureNotReversed(UUID hostId, CashEntry entry) {
        boolean isReversal = "REVERSAL".equalsIgnoreCase(entry.getCorrectionKind());
        if (isReversal || cashEntryRepository.isEntryReversed(hostId, entry.getId())) {
            throw new ConflictException(MSG_REVERSED);
        }
    }

    private TemplateType resolveTemplateType(String direction) {
        if ("IN".equalsIgnoreCase(direction)) {
            return TemplateType.RECEIPT;
        }
        if ("OUT".equalsIgnoreCase(direction)) {
            return TemplateType.DISBURSEMENT;
        }
        throw new BadRequestException(MSG_RENDER_FAILED);
    }

    private TemplateVersion resolveTemplateVersion(UUID hostId, TemplateType expectedType, UUID requestedVersionId) {
        if (requestedVersionId != null) {
            TemplateVersion version = templateVersionRepository.findByIdAndTemplate_Host_Id(requestedVersionId, hostId)
                    .orElseThrow(() -> new BadRequestException(MSG_NO_TEMPLATE));
            DocumentTemplate template = version.getTemplate();
            if (!template.isActive() || template.getType() != expectedType) {
                throw new BadRequestException(MSG_NO_TEMPLATE);
            }
            return version;
        }

        DocumentTemplate defaultTemplate = documentTemplateRepository
                .findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, expectedType)
                .orElseThrow(() -> new BadRequestException(MSG_NO_TEMPLATE));

        return templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(defaultTemplate.getId())
                .orElseThrow(() -> new BadRequestException(MSG_NO_TEMPLATE));
    }

    private byte[] renderDocument(SessionIdentity identity, UUID entryId, TemplateVersion version, DocumentData data, String format) {
        try {
            byte[] templateBytes = fileStorageService.readBytes(version.getFileKey());
            return documentGenerator.generate(templateBytes, version.getFileType(), data, format);
        } catch (RuntimeException ex) {
            log.error("UC60 render failed for entryId={}, versionId={}: {}", entryId, version.getId(), ex.getMessage(), ex);
            recordAudit(identity, entryId, null, version.getId(), "EXPORT_FAILED", format,
                    "Lỗi cấu trúc mẫu biểu hoặc thiếu dữ liệu cốt lõi");
            throw new BadRequestException(MSG_RENDER_FAILED);
        }
    }

    private boolean isStoredFileReadable(String fileKey) {
        try {
            byte[] bytes = fileStorageService.readBytes(fileKey);
            return bytes != null && bytes.length > 0;
        } catch (RuntimeException ex) {
            log.warn("Cached voucher file {} is missing or unreadable: {}", fileKey, ex.getMessage());
            return false;
        }
    }

    private String normalizeFormat(String rawFormat) {
        if (rawFormat == null || rawFormat.isBlank()) {
            return "PDF";
        }
        String normalized = rawFormat.trim().toUpperCase(Locale.ROOT);
        if (!"PDF".equals(normalized) && !"DOCX".equals(normalized)) {
            throw new BadRequestException("Định dạng xuất không hợp lệ. Chỉ hỗ trợ PDF hoặc DOCX.");
        }
        return normalized;
    }

    private String buildFileName(CashEntry entry, TemplateType type, String format) {
        String prefix = type == TemplateType.RECEIPT ? "Phieu_thu_" : "Phieu_chi_";
        String shortId = entry.getId().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        String datePart = FILE_DATE_FMT.format(entry.getOccurredAt());
        String ext = "DOCX".equalsIgnoreCase(format) ? ".docx" : ".pdf";
        return prefix + shortId + "_" + datePart + ext;
    }

    private String serializeSnapshot(DocumentData data) {
        try {
            return objectMapper.writeValueAsString(data);
        } catch (Exception ex) {
            log.warn("Failed to serialize voucher dataSnapshot: {}", ex.getMessage());
            return "{}";
        }
    }

    private CashVoucherExportResponse toResponse(ExportedDocument doc, TemplateType type, boolean reusedFromCache) {
        return new CashVoucherExportResponse(
                doc.getId(),
                doc.getEntryId(),
                type,
                doc.getUsedVersion().getId(),
                doc.getFileName(),
                doc.getFormat(),
                doc.getFileSize(),
                "/api/v1/cash-ledger/vouchers/" + doc.getId() + "/download",
                reusedFromCache,
                doc.getGeneratedAt() != null ? doc.getGeneratedAt() : clock.instant()
        );
    }

    private void recordAudit(SessionIdentity identity, UUID entryId, UUID exportedDocumentId,
                             UUID templateVersionId, String action, String format, String detail) {
        try {
            auditTx.executeWithoutResult(status -> exportAuditLogRepository.save(DocumentExportAuditLog.builder()
                    .id(UUID.randomUUID())
                    .actorAccountId(identity.principal().accountId())
                    .actorRole(AccountRole.HOST.name())
                    .hostId(identity.principal().hostId())
                    .entryId(entryId)
                    .exportedDocumentId(exportedDocumentId)
                    .templateVersionId(templateVersionId)
                    .action(action)
                    .format(format != null ? format : "PDF")
                    .detail(detail != null && detail.length() > 500 ? detail.substring(0, 500) : detail)
                    .createdAt(Instant.now(clock))
                    .build()));
        } catch (RuntimeException ex) {
            log.warn("Could not persist UC60 export audit log (action={}): {}", action, ex.getMessage());
        }
    }
}
