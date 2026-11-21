package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;

import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentExportServiceImpl implements DocumentExportService {

    private final List<DocumentDataExtractor> extractors;
    private final DocumentTemplateRepository documentTemplateRepository;
    private final TemplateVersionRepository templateVersionRepository;
    private final ExportedDocumentRepository exportedDocumentRepository;
    private final RentalContractRepository rentalContractRepository;
    private final DepositContractRepository depositContractRepository;
    private final HandoverReportRepository handoverReportRepository;
    private final HostRepository hostRepository;
    private final FileStorageService fileStorageService;
    private final DocumentGenerator documentGenerator;
    private final PdfWatermarkService pdfWatermarkService;
    private final PreviewSessionManager previewSessionManager;
    private final ObjectMapper objectMapper;
    private final DocumentTemplateParser documentTemplateParser;

    @Override
    @Transactional(readOnly = true)
    public DocumentExportOptionsResponse getExportOptions(TemplateType sourceType, UUID sourceId, UUID hostId) {
        SourceEligibility eligibility = checkSourceEligibility(sourceType, sourceId, hostId);

        DocumentDataExtractor extractor = findExtractor(sourceType);
        DocumentData extractedData = extractor.extract(sourceId, hostId);

        // Find all active templates of the Host (show all templates for selection, prioritizing matching category)
        List<DocumentTemplate> allTemplates = documentTemplateRepository.findByHost_IdAndActive(
                hostId, true, Sort.by(Sort.Direction.DESC, "isDefault", "updatedAt"));

        List<DocumentTemplate> templates = new ArrayList<>(allTemplates);
        templates.sort((t1, t2) -> {
            boolean m1 = t1.getType() == sourceType;
            boolean m2 = t2.getType() == sourceType;
            if (m1 && !m2) return -1;
            if (!m1 && m2) return 1;
            if (t1.isDefault() && !t2.isDefault()) return -1;
            if (!t1.isDefault() && t2.isDefault()) return 1;
            return 0;
        });

        UUID defaultVersionId = null;
        List<String> defaultVars = new ArrayList<>();
        List<DocumentExportOptionsResponse.TemplateOption> templateOptions = new ArrayList<>();

        for (DocumentTemplate t : templates) {
            Optional<TemplateVersion> verOpt = templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(t.getId());
            if (verOpt.isPresent()) {
                TemplateVersion v = verOpt.get();
                List<String> orderedVars = v.getDetectedVariables();
                try {
                    byte[] fileBytes = fileStorageService.readBytes(v.getFileKey());
                    List<String> parsed = documentTemplateParser.extractVariables(fileBytes, v.getTemplate().getName() + ".docx");
                    if (parsed != null && !parsed.isEmpty()) {
                        orderedVars = parsed;
                    }
                } catch (Exception ignored) {
                }

                boolean isDefault = t.isDefault() && (t.getType() == sourceType);
                if (defaultVersionId == null || isDefault) {
                    defaultVersionId = v.getId();
                    defaultVars = orderedVars;
                }
                templateOptions.add(DocumentExportOptionsResponse.TemplateOption.builder()
                        .templateId(t.getId())
                        .name(t.getName())
                        .type(t.getType())
                        .isDefault(isDefault)
                        .latestVersionId(v.getId())
                        .versionNo(v.getVersionNo())
                        .fileType(v.getFileType())
                        .detectedVariables(orderedVars)
                        .build());
            }
        }

        return DocumentExportOptionsResponse.builder()
                .sourceSummary(eligibility.summary())
                .sourceStatus(eligibility.status())
                .eligibleForExport(eligibility.eligible())
                .ineligibleReason(eligibility.ineligibleReason())
                .defaultTemplateVersionId(defaultVersionId)
                .availableTemplates(templateOptions)
                .extractedData(extractedData)
                .templateVariables(defaultVars)
                .build();
    }

    @Override
    @Transactional
    public ExportedDocumentResponse export(ExportCmd cmd, UUID hostId) {
        SourceEligibility eligibility = checkSourceEligibility(cmd.getSourceType(), cmd.getSourceId(), hostId);
        if (!eligibility.eligible()) {
            throw new ConflictException(eligibility.ineligibleReason() != null ? eligibility.ineligibleReason() : DocumentMessages.DOCUMENT_SOURCE_NOT_ELIGIBLE);
        }

        TemplateVersion version = resolveTemplateVersion(cmd.getSourceType(), cmd.getTemplateVersionId(), hostId);

        DocumentDataExtractor extractor = findExtractor(cmd.getSourceType());
        DocumentData data = extractor.extract(cmd.getSourceId(), hostId);

        // Apply Host overrides and custom variables (Trường hợp 2)
        applyOverrides(data, cmd.getOverrideValues());

        // Validate mandatory customer identity if template requires it
        validateRequiredPartyInfo(version, data);

        // Generate Document
        byte[] templateBytes = fileStorageService.readBytes(version.getFileKey());
        String format = (cmd.getFormat() != null && "DOCX".equalsIgnoreCase(cmd.getFormat())) ? "DOCX" : "PDF";
        byte[] generatedBytes = documentGenerator.generate(templateBytes, version.getFileType(), data, format);

        String ext = format.equalsIgnoreCase("DOCX") ? ".docx" : ".pdf";
        String outFileName = version.getTemplate().getName() + "_" + System.currentTimeMillis() + ext;

        FileStorageService.StoredFile storedFile = fileStorageService.store(generatedBytes, outFileName, "exported_docs");

        // Serialize snapshot
        String snapshotJson;
        try {
            snapshotJson = objectMapper.writeValueAsString(data);
        } catch (Exception e) {
            log.error("Lỗi khi serialize dataSnapshot: {}", e.getMessage());
            snapshotJson = "{}";
        }

        Host host = hostRepository.getReferenceById(hostId);
        ExportedDocument exported = ExportedDocument.builder()
                .host(host)
                .usedVersion(version)
                .format(format)
                .fileName(outFileName)
                .fileKey(storedFile.fileKey())
                .fileUrl(storedFile.fileUrl())
                .fileSize(storedFile.fileSize())
                .dataSnapshot(snapshotJson)
                .build();

        // Assign single source XOR
        assignSingleSource(exported, cmd.getSourceType(), cmd.getSourceId());

        ExportedDocument saved = exportedDocumentRepository.save(exported);

        return mapToExportedResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentPreviewResponse preview(ExportCmd cmd, UUID hostId) {
        // UC79: Preview is allowed for both active and draft/unconfirmed sources
        SourceEligibility eligibility = checkSourceEligibility(cmd.getSourceType(), cmd.getSourceId(), hostId);

        TemplateVersion version = resolveTemplateVersion(cmd.getSourceType(), cmd.getTemplateVersionId(), hostId);

        DocumentDataExtractor extractor = findExtractor(cmd.getSourceType());
        DocumentData data = extractor.extract(cmd.getSourceId(), hostId);

        // Apply Host overrides and custom variables (Trường hợp 2)
        applyOverrides(data, cmd.getOverrideValues());

        // Generate base PDF
        byte[] templateBytes = fileStorageService.readBytes(version.getFileKey());
        byte[] pdfBytes = documentGenerator.generate(templateBytes, version.getFileType(), data, "PDF");

        // Stamp watermark (Use ASCII uppercase so PDType1Font Helvetica renders without WinAnsi exceptions)
        String watermarkText = eligibility.eligible() ? "BAN XEM TRUOC / PREVIEW" : "BAN NHAP - CHUA XAC NHAN";
        byte[] watermarkedPdf = pdfWatermarkService.addWatermark(pdfBytes, watermarkText);

        return previewSessionManager.createSession(
                watermarkedPdf, hostId, version.getTemplate().getName(), version.getId(), version.getVersionNo());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExportedDocumentResponse> getExportHistory(TemplateType sourceType, UUID sourceId, UUID hostId) {
        List<ExportedDocument> history = switch (sourceType) {
            case RENTAL_CONTRACT, DEPOSIT_CONTRACT -> exportedDocumentRepository.findByContractIdOrderByGeneratedAtDesc(sourceId);
            case HANDOVER -> exportedDocumentRepository.findByHandoverIdOrderByGeneratedAtDesc(sourceId);
            case INVOICE -> exportedDocumentRepository.findByInvoiceIdOrderByGeneratedAtDesc(sourceId);
            case RECEIPT, DISBURSEMENT -> exportedDocumentRepository.findByEntryIdOrderByGeneratedAtDesc(sourceId);
        };

        return history.stream()
                .filter(doc -> doc.getHost().getId().equals(hostId))
                .map(this::mapToExportedResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] downloadExportedDocument(UUID documentId, UUID hostId) {
        ExportedDocument doc = exportedDocumentRepository.findByIdAndHost_Id(documentId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.DOCUMENT_SOURCE_NOT_FOUND));
        return fileStorageService.readBytes(doc.getFileKey());
    }

    @Override
    @Transactional(readOnly = true)
    public ExportedDocument getExportedDocumentDetail(UUID documentId, UUID hostId) {
        return exportedDocumentRepository.findByIdAndHost_Id(documentId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.DOCUMENT_SOURCE_NOT_FOUND));
    }

    private DocumentDataExtractor findExtractor(TemplateType type) {
        return extractors.stream()
                .filter(e -> e.supports(type))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Không tìm thấy bộ trích xuất dữ liệu cho loại: " + type));
    }

    private TemplateVersion resolveTemplateVersion(TemplateType type, UUID versionId, UUID hostId) {
        if (versionId != null) {
            return templateVersionRepository.findByIdAndTemplate_Host_Id(versionId, hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.TEMPLATE_NOT_FOUND));
        }

        // Find default active of this type
        Optional<DocumentTemplate> defTemplateOpt = documentTemplateRepository
                .findFirstByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, type);
        if (defTemplateOpt.isPresent()) {
            return templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(defTemplateOpt.get().getId())
                    .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.TEMPLATE_NOT_FOUND));
        }

        // Fallback: If no default for this type, find any active template of the Host
        List<DocumentTemplate> anyTemplates = documentTemplateRepository.findByHost_IdAndActive(
                hostId, true, Sort.by(Sort.Direction.DESC, "isDefault", "updatedAt"));
        if (!anyTemplates.isEmpty()) {
            return templateVersionRepository.findFirstByTemplate_IdOrderByVersionNoDesc(anyTemplates.get(0).getId())
                    .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.TEMPLATE_NOT_FOUND));
        }

        throw new ResourceNotFoundException(DocumentMessages.TEMPLATE_DEFAULT_NOT_FOUND);
    }

    private void applyOverrides(DocumentData data, Map<String, String> overrides) {
        if (overrides == null || overrides.isEmpty()) return;
        Map<String, String> values = data.getValues();
        for (Map.Entry<String, String> entry : overrides.entrySet()) {
            String key = entry.getKey().replaceAll("[{}]", "").trim();
            String val = entry.getValue() != null ? entry.getValue().trim() : "";
            if (!val.isEmpty()) {
                values.put(key, val);
            } else {
                values.put(key, "---");
            }
        }
    }

    private void validateRequiredPartyInfo(TemplateVersion version, DocumentData data) {
        // Tất cả các biến đều là tùy chọn; nếu dữ liệu thiếu sẽ tự động điền "---" để tránh lộ placeholder
    }

    private void assignSingleSource(ExportedDocument doc, TemplateType type, UUID sourceId) {
        switch (type) {
            case RENTAL_CONTRACT, DEPOSIT_CONTRACT -> doc.setContractId(sourceId);
            case HANDOVER -> doc.setHandoverId(sourceId);
            case INVOICE -> doc.setInvoiceId(sourceId);
            case RECEIPT, DISBURSEMENT -> doc.setEntryId(sourceId);
        }
    }

    private SourceEligibility checkSourceEligibility(TemplateType type, UUID sourceId, UUID hostId) {
        if (type == TemplateType.RENTAL_CONTRACT) {
            RentalContract c = rentalContractRepository.findByIdAndHost_Id(sourceId, hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.DOCUMENT_SOURCE_NOT_FOUND));
            String roomCode = c.getCurrentTenancy() != null && c.getCurrentTenancy().getRoom() != null
                    ? c.getCurrentTenancy().getRoom().getCode() : "---";
            String custName = c.getCustomer() != null ? c.getCustomer().getFullName() : "---";
            String summary = "Hợp đồng thuê: " + c.getContractNumber() + " - Khách: " + custName + " - Phòng: " + roomCode;
            boolean eligible = c.getStatus() == RentalStatus.ACTIVE || c.getStatus() == RentalStatus.TERMINATED;
            String reason = !eligible ? DocumentMessages.CONTRACT_DRAFT_CANNOT_EXPORT : null;
            return new SourceEligibility(summary, c.getStatus().name(), eligible, reason);
        } else if (type == TemplateType.DEPOSIT_CONTRACT) {
            DepositContract d = depositContractRepository.findByIdAndHost_Id(sourceId, hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.DOCUMENT_SOURCE_NOT_FOUND));
            String roomCode = d.getRoom() != null ? d.getRoom().getCode() : "---";
            String custName = d.getCustomer() != null ? d.getCustomer().getFullName() : "---";
            String summary = "Hợp đồng đặt cọc: " + d.getContractNumber() + " - Khách: " + custName + " - Phòng: " + roomCode;
            boolean eligible = d.getStatus() == DepositStatus.RESERVED || d.getStatus() == DepositStatus.CONVERTED;
            String reason = !eligible ? "Hợp đồng đặt cọc chưa đủ điều kiện xuất chính thức (chỉ được phép xem trước)" : null;
            return new SourceEligibility(summary, d.getStatus().name(), eligible, reason);
        } else if (type == TemplateType.HANDOVER) {
            HandoverReport h = handoverReportRepository.findByIdAndHostId(sourceId, hostId)
                    .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.DOCUMENT_SOURCE_NOT_FOUND));
            String title = h.getType() == HandoverType.MOVE_IN ? "Biên bản nhận phòng" : "Biên bản trả phòng";
            String summary = title + " - Thời điểm: " + (h.getOccurredAt() != null ? h.getOccurredAt().toString() : "---");
            boolean eligible = h.isConfirmed();
            String reason = !eligible ? DocumentMessages.HANDOVER_NOT_CONFIRMED_CANNOT_EXPORT : null;
            return new SourceEligibility(summary, h.isConfirmed() ? "CONFIRMED" : "DRAFT", eligible, reason);
        }

        throw new BadRequestException("Loại chứng từ chưa được hỗ trợ xuất: " + type);
    }

    private ExportedDocumentResponse mapToExportedResponse(ExportedDocument doc) {
        TemplateVersion ver = doc.getUsedVersion();
        String templateName = (ver != null && ver.getTemplate() != null) ? ver.getTemplate().getName() : "Mẫu tài liệu";
        Integer versionNo = ver != null ? ver.getVersionNo() : 1;
        UUID versionId = ver != null ? ver.getId() : null;

        return ExportedDocumentResponse.builder()
                .id(doc.getId())
                .templateVersionId(versionId)
                .templateName(templateName)
                .versionNo(versionNo)
                .fileName(doc.getFileName())
                .fileUrl(doc.getFileUrl())
                .downloadUrl("/api/v1/documents/" + doc.getId() + "/download")
                .format(doc.getFormat())
                .fileSize(doc.getFileSize())
                .generatedAt(doc.getGeneratedAt())
                .dataSnapshot(doc.getDataSnapshot())
                .build();
    }

    private record SourceEligibility(
            String summary,
            String status,
            boolean eligible,
            String ineligibleReason
    ) {}
}
