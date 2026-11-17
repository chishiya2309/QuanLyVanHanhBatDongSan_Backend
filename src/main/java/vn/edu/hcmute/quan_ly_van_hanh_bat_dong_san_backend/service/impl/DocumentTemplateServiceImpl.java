package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DocumentMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateTemplateInfoRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DocumentTemplateRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.ExportedDocumentRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.TemplateVersionRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DocumentTemplateParser;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DocumentTemplateService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.FileStorageService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.TemplateVariableRegistry;

import java.io.IOException;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentTemplateServiceImpl implements DocumentTemplateService {

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024; // 10MB

    private final DocumentTemplateRepository templateRepository;
    private final TemplateVersionRepository versionRepository;
    private final ExportedDocumentRepository exportedDocumentRepository;
    private final HostRepository hostRepository;
    private final TemplateVariableRegistry variableRegistry;
    private final DocumentTemplateParser templateParser;
    private final FileStorageService fileStorageService;

    @Override
    @Transactional(readOnly = true)
    public List<DocumentTemplateResponse> listTemplates(UUID hostId, TemplateType type, Boolean active, String keyword) {
        log.info("Lấy danh sách mẫu tài liệu cho hostId={}, type={}, active={}, keyword={}", hostId, type, active, keyword);
        String cleanKeyword = (keyword != null && !keyword.trim().isEmpty()) ? keyword.trim() : null;

        Specification<DocumentTemplate> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("host").get("id"), hostId));
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (cleanKeyword != null && !cleanKeyword.isBlank()) {
                String pattern = "%" + cleanKeyword.toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)
                ));
            }
            query.orderBy(cb.desc(root.get("isDefault")), cb.desc(root.get("updatedAt")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        List<DocumentTemplate> templates = templateRepository.findAll(spec);
        return templates.stream().map(DocumentTemplateResponse::from).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentTemplateDetailResponse getTemplateDetail(UUID hostId, UUID templateId) {
        log.info("Lấy chi tiết mẫu tài liệu id={} cho hostId={}", templateId, hostId);
        DocumentTemplate template = templateRepository.findByIdAndHost_Id(templateId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.TEMPLATE_NOT_FOUND));

        boolean usedInExport = exportedDocumentRepository.existsByTemplateId(templateId);
        return DocumentTemplateDetailResponse.from(template, usedInExport);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DocumentTemplateDetailResponse uploadTemplate(UUID hostId,
                                                         MultipartFile file,
                                                         String name,
                                                         TemplateType type,
                                                         String description,
                                                         Boolean isDefault) {
        log.info("Tải lên mẫu tài liệu mới: name='{}', type={}, hostId={}", name, type, hostId);

        if (name == null || name.trim().isEmpty() || type == null) {
            throw new BadRequestException(DocumentMessages.TEMPLATE_NAME_OR_TYPE_REQUIRED);
        }

        String fileType = validateAndDetectFileType(file);
        byte[] fileBytes = extractFileBytes(file);
        List<String> detectedVariables = templateParser.extractVariables(fileBytes, file.getOriginalFilename());

        Host host = hostRepository.findById(hostId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin Host"));

        // Xác định cờ mặc định
        boolean shouldBeDefault;
        if (Boolean.TRUE.equals(isDefault)) {
            templateRepository.unsetAllDefaults(hostId, type);
            shouldBeDefault = true;
        } else {
            // Nếu chưa có mẫu mặc định active nào của loại này -> tự động gán isDefault = true
            boolean hasActiveDefault = templateRepository.existsByHost_IdAndTypeAndIsDefaultTrueAndActiveTrue(hostId, type);
            shouldBeDefault = !hasActiveDefault;
        }

        FileStorageService.StoredFile storedFile = fileStorageService.store(
                fileBytes,
                file.getOriginalFilename(),
                "templates/" + hostId
        );

        DocumentTemplate template = DocumentTemplate.builder()
                .host(host)
                .name(name.trim())
                .type(type)
                .description(description != null ? description.trim() : null)
                .isDefault(shouldBeDefault)
                .active(true)
                .build();

        TemplateVersion version1 = TemplateVersion.builder()
                .template(template)
                .versionNo(1)
                .fileUrl(storedFile.fileUrl())
                .fileKey(storedFile.fileKey())
                .fileName(storedFile.originalFilename())
                .fileSize(storedFile.fileSize())
                .fileType(fileType)
                .changeNote("Phiên bản khởi tạo")
                .detectedVariables(detectedVariables)
                .build();

        template.addVersion(version1);
        DocumentTemplate saved = templateRepository.save(template);

        return DocumentTemplateDetailResponse.from(saved, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TemplateVersionResponse replaceFileVersion(UUID hostId,
                                                      UUID templateId,
                                                      MultipartFile file,
                                                      String changeNote) {
        log.info("Thay thế file phiên bản mới cho templateId={}, hostId={}", templateId, hostId);

        DocumentTemplate template = templateRepository.findByIdAndHost_IdForUpdate(templateId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.TEMPLATE_NOT_FOUND));

        if (!template.isActive()) {
            throw new ConflictException("Không thể cập nhật tệp mẫu cho mẫu tài liệu đã ngừng hoạt động");
        }

        String fileType = validateAndDetectFileType(file);
        byte[] fileBytes = extractFileBytes(file);
        List<String> detectedVariables = templateParser.extractVariables(fileBytes, file.getOriginalFilename());

        FileStorageService.StoredFile storedFile = fileStorageService.store(
                fileBytes,
                file.getOriginalFilename(),
                "templates/" + hostId
        );

        int maxVersionNo = versionRepository.findMaxVersionNoByTemplateId(templateId);
        int newVersionNo = maxVersionNo + 1;

        TemplateVersion newVersion = TemplateVersion.builder()
                .template(template)
                .versionNo(newVersionNo)
                .fileUrl(storedFile.fileUrl())
                .fileKey(storedFile.fileKey())
                .fileName(storedFile.originalFilename())
                .fileSize(storedFile.fileSize())
                .fileType(fileType)
                .changeNote(changeNote != null && !changeNote.trim().isEmpty() ? changeNote.trim() : "Cập nhật phiên bản " + newVersionNo)
                .detectedVariables(detectedVariables)
                .build();

        template.addVersion(newVersion);
        templateRepository.save(template);

        return TemplateVersionResponse.from(newVersion);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DocumentTemplateDetailResponse updateTemplateInfo(UUID hostId,
                                                              UUID templateId,
                                                              UpdateTemplateInfoRequest request) {
        log.info("Cập nhật thông tin templateId={}, hostId={}", templateId, hostId);

        DocumentTemplate template = templateRepository.findByIdAndHost_Id(templateId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.TEMPLATE_NOT_FOUND));

        if (request.getType() != null && request.getType() != template.getType()) {
            boolean usedInExport = exportedDocumentRepository.existsByTemplateId(templateId);
            if (usedInExport) {
                throw new ConflictException(DocumentMessages.TEMPLATE_TYPE_CANNOT_CHANGE_USED);
            }
            if (template.isDefault()) {
                templateRepository.unsetOtherDefaults(hostId, request.getType(), templateId);
            }
        }

        template.updateInfo(request.getName(), request.getDescription(), request.getType());
        DocumentTemplate saved = templateRepository.save(template);

        boolean usedInExport = exportedDocumentRepository.existsByTemplateId(templateId);
        return DocumentTemplateDetailResponse.from(saved, usedInExport);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DocumentTemplateDetailResponse setDefaultTemplate(UUID hostId, UUID templateId) {
        log.info("Đặt làm mẫu mặc định: templateId={}, hostId={}", templateId, hostId);

        DocumentTemplate template = templateRepository.findByIdAndHost_IdForUpdate(templateId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.TEMPLATE_NOT_FOUND));

        if (!template.isActive()) {
            throw new ConflictException(DocumentMessages.TEMPLATE_INACTIVE_CANNOT_SET_DEFAULT);
        }

        templateRepository.unsetOtherDefaults(hostId, template.getType(), templateId);
        template.setDefault(true);
        DocumentTemplate saved = templateRepository.save(template);

        boolean usedInExport = exportedDocumentRepository.existsByTemplateId(templateId);
        return DocumentTemplateDetailResponse.from(saved, usedInExport);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DocumentTemplateDetailResponse deactivateTemplate(UUID hostId, UUID templateId) {
        log.info("Ngừng hoạt động mẫu templateId={}, hostId={}", templateId, hostId);

        DocumentTemplate template = templateRepository.findByIdAndHost_IdForUpdate(templateId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.TEMPLATE_NOT_FOUND));

        if (template.isDefault()) {
            long activeCount = templateRepository.countByHost_IdAndTypeAndActiveTrue(hostId, template.getType());
            if (activeCount <= 1) {
                throw new ConflictException(DocumentMessages.TEMPLATE_DEFAULT_CANNOT_DEACTIVATE);
            }
            template.setDefault(false);
        }

        template.setActive(false);
        DocumentTemplate saved = templateRepository.save(template);

        boolean usedInExport = exportedDocumentRepository.existsByTemplateId(templateId);
        return DocumentTemplateDetailResponse.from(saved, usedInExport);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DocumentTemplateDetailResponse activateTemplate(UUID hostId, UUID templateId) {
        log.info("Kích hoạt lại mẫu templateId={}, hostId={}", templateId, hostId);

        DocumentTemplate template = templateRepository.findByIdAndHost_Id(templateId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.TEMPLATE_NOT_FOUND));

        template.setActive(true);
        DocumentTemplate saved = templateRepository.save(template);

        boolean usedInExport = exportedDocumentRepository.existsByTemplateId(templateId);
        return DocumentTemplateDetailResponse.from(saved, usedInExport);
    }

    @Override
    public List<TemplateVariableResponse> getSupportedVariables(TemplateType type) {
        if (type == null) {
            return Collections.emptyList();
        }
        return variableRegistry.getSupportedVariables(type).stream()
                .map(TemplateVariableResponse::from)
                .toList();
    }

    @Override
    public ValidationResultResponse validateFile(MultipartFile file, TemplateType type) {
        validateAndDetectFileType(file);
        byte[] fileBytes = extractFileBytes(file);
        List<String> detected = templateParser.extractVariables(fileBytes, file.getOriginalFilename());

        Set<String> supported = (type != null) ? variableRegistry.getSupportedVariableKeys(type) : Collections.emptySet();
        Set<String> required = (type != null) ? variableRegistry.getRequiredVariableKeys(type) : Collections.emptySet();

        Set<String> detectedSet = new TreeSet<>(detected);
        List<String> unsupported = detected.stream().filter(v -> !supported.contains(v)).toList();
        List<String> missing = required.stream().filter(v -> !detectedSet.contains(v)).toList();

        ValidationResult result = ValidationResult.builder()
                .valid(unsupported.isEmpty())
                .detectedVariables(detected)
                .missingRequiredVariables(missing)
                .unsupportedVariables(unsupported)
                .build();

        return ValidationResultResponse.from(result);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] loadTemplateFileBytes(UUID hostId, UUID templateId, Integer versionNo) {
        TemplateVersion version = resolveVersion(hostId, templateId, versionNo);
        return fileStorageService.readBytes(version.getFileKey());
    }

    @Override
    @Transactional(readOnly = true)
    public String getTemplateFilename(UUID hostId, UUID templateId, Integer versionNo) {
        TemplateVersion version = resolveVersion(hostId, templateId, versionNo);
        return version.getFileName();
    }

    private TemplateVersion resolveVersion(UUID hostId, UUID templateId, Integer versionNo) {
        DocumentTemplate template = templateRepository.findByIdAndHost_Id(templateId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException(DocumentMessages.TEMPLATE_NOT_FOUND));

        if (versionNo != null) {
            return template.getVersions().stream()
                    .filter(v -> v.getVersionNo().equals(versionNo))
                    .findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phiên bản " + versionNo + " của mẫu tài liệu"));
        } else {
            return template.getLatestVersion()
                    .orElseThrow(() -> new ResourceNotFoundException("Mẫu tài liệu chưa có phiên bản tệp nào"));
        }
    }

    private String validateAndDetectFileType(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException(DocumentMessages.TEMPLATE_FILE_INVALID_FORMAT);
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BadRequestException(DocumentMessages.TEMPLATE_FILE_TOO_LARGE);
        }

        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null) {
            throw new BadRequestException(DocumentMessages.TEMPLATE_FILE_INVALID_FORMAT);
        }

        String lower = originalFilename.toLowerCase();
        if (lower.endsWith(".docx")) {
            return "DOCX";
        } else if (lower.endsWith(".pdf")) {
            return "PDF";
        } else {
            throw new BadRequestException(DocumentMessages.TEMPLATE_FILE_INVALID_FORMAT);
        }
    }

    private byte[] extractFileBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            log.error("Không thể đọc nội dung tệp tải lên: {}", e.getMessage(), e);
            throw new BadRequestException(DocumentMessages.TEMPLATE_FILE_CORRUPTED);
        }
    }
}
