package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DocumentMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateTemplateInfoRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DocumentTemplateService;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/document-templates")
@RequiredArgsConstructor
@Tag(name = "Document Template Management", description = "Quản lý mẫu tài liệu và phiên bản (UC77)")
public class DocumentTemplateController {

    private final DocumentTemplateService documentTemplateService;

    @GetMapping
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Lấy danh sách mẫu tài liệu")
    public ResponseEntity<ApiResponse<List<DocumentTemplateResponse>>> listTemplates(
            @RequestParam(value = "type", required = false) TemplateType type,
            @RequestParam(value = "active", required = false) Boolean active,
            @RequestParam(value = "keyword", required = false) String keyword) {
        UUID hostId = getCurrentHostId();
        List<DocumentTemplateResponse> templates = documentTemplateService.listTemplates(hostId, type, active, keyword);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy danh sách mẫu tài liệu thành công", templates));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Chi tiết mẫu tài liệu và lịch sử phiên bản")
    public ResponseEntity<ApiResponse<DocumentTemplateDetailResponse>> getTemplateDetail(
            @PathVariable("id") UUID id) {
        UUID hostId = getCurrentHostId();
        DocumentTemplateDetailResponse response = documentTemplateService.getTemplateDetail(hostId, id);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy chi tiết mẫu tài liệu thành công", response));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Tải lên mẫu tài liệu mới")
    public ResponseEntity<ApiResponse<DocumentTemplateDetailResponse>> uploadTemplate(
            @RequestParam("file") MultipartFile file,
            @RequestParam("name") String name,
            @RequestParam("type") TemplateType type,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "isDefault", required = false) Boolean isDefault) {
        UUID hostId = getCurrentHostId();
        DocumentTemplateDetailResponse response = documentTemplateService.uploadTemplate(
                hostId, file, name, type, description, isDefault);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>(HttpStatus.CREATED.value(), "Tải lên mẫu tài liệu thành công", response));
    }

    @PostMapping(value = "/{id}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Thay thế file mẫu (Tạo phiên bản mới)")
    public ResponseEntity<ApiResponse<TemplateVersionResponse>> replaceVersion(
            @PathVariable("id") UUID id,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "changeNote", required = false) String changeNote) {
        UUID hostId = getCurrentHostId();
        TemplateVersionResponse response = documentTemplateService.replaceFileVersion(hostId, id, file, changeNote);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Tạo phiên bản mới thành công", response));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Cập nhật thông tin mẫu tài liệu")
    public ResponseEntity<ApiResponse<DocumentTemplateDetailResponse>> updateTemplateInfo(
            @PathVariable("id") UUID id,
            @Valid @RequestBody UpdateTemplateInfoRequest request) {
        UUID hostId = getCurrentHostId();
        DocumentTemplateDetailResponse response = documentTemplateService.updateTemplateInfo(hostId, id, request);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Cập nhật thông tin mẫu thành công", response));
    }

    @PatchMapping("/{id}/default")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Đặt làm mẫu mặc định")
    public ResponseEntity<ApiResponse<DocumentTemplateDetailResponse>> setDefault(
            @PathVariable("id") UUID id) {
        UUID hostId = getCurrentHostId();
        DocumentTemplateDetailResponse response = documentTemplateService.setDefaultTemplate(hostId, id);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Đặt làm mẫu mặc định thành công", response));
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Ngừng sử dụng mẫu tài liệu")
    public ResponseEntity<ApiResponse<DocumentTemplateDetailResponse>> deactivate(
            @PathVariable("id") UUID id) {
        UUID hostId = getCurrentHostId();
        DocumentTemplateDetailResponse response = documentTemplateService.deactivateTemplate(hostId, id);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Ngừng sử dụng mẫu tài liệu thành công", response));
    }

    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Kích hoạt lại mẫu tài liệu")
    public ResponseEntity<ApiResponse<DocumentTemplateDetailResponse>> activate(
            @PathVariable("id") UUID id) {
        UUID hostId = getCurrentHostId();
        DocumentTemplateDetailResponse response = documentTemplateService.activateTemplate(hostId, id);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Kích hoạt lại mẫu tài liệu thành công", response));
    }

    @GetMapping("/supported-variables")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Tra cứu danh sách biến hỗ trợ theo loại mẫu")
    public ResponseEntity<ApiResponse<List<TemplateVariableResponse>>> getSupportedVariables(
            @RequestParam("type") TemplateType type) {
        List<TemplateVariableResponse> variables = documentTemplateService.getSupportedVariables(type);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy danh sách biến hỗ trợ thành công", variables));
    }

    @PostMapping(value = "/validate-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Kiểm tra tệp mẫu trước khi lưu (Dry-run validation)")
    public ResponseEntity<ApiResponse<ValidationResultResponse>> validateFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam("type") TemplateType type) {
        ValidationResultResponse response = documentTemplateService.validateFile(file, type);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Kiểm tra tệp mẫu thành công", response));
    }

    @GetMapping("/{id}/download")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Tải file mẫu về")
    public ResponseEntity<byte[]> downloadTemplate(
            @PathVariable("id") UUID id,
            @RequestParam(value = "versionNo", required = false) Integer versionNo) {
        UUID hostId = getCurrentHostId();
        byte[] bytes = documentTemplateService.loadTemplateFileBytes(hostId, id, versionNo);
        String filename = documentTemplateService.getTemplateFilename(hostId, id, versionNo);

        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        String lower = filename.toLowerCase();
        if (lower.endsWith(".docx")) {
            mediaType = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        } else if (lower.endsWith(".pdf")) {
            mediaType = MediaType.APPLICATION_PDF;
        }

        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + encodedFilename + "\"; filename*=UTF-8''" + encodedFilename)
                .body(bytes);
    }

    private UUID getCurrentHostId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof SessionIdentity identity)) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, DocumentMessages.SESSION_INVALID);
        }
        if (identity.principal() == null || identity.principal().hostId() == null) {
            throw new AuthFailure(HttpStatus.FORBIDDEN, DocumentMessages.FORBIDDEN);
        }
        return identity.principal().hostId();
    }
}
