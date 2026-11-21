package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DocumentMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExportDocumentRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PreviewDocumentRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExportedDocumentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.ExportedDocument;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ExportCmd;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DocumentExportService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PreviewSessionManager;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/documents")
@RequiredArgsConstructor
@Tag(name = "Document Generation & Export", description = "Sinh tài liệu từ mẫu và xem trước (UC78, UC79)")
public class DocumentExportController {

    private final DocumentExportService documentExportService;
    private final PreviewSessionManager previewSessionManager;

    @PostMapping("/export")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Sinh và xuất tài liệu chính thức (UC78)")
    public ResponseEntity<ApiResponse<ExportedDocumentResponse>> exportDocument(
            @Valid @RequestBody ExportDocumentRequest request) {
        UUID hostId = getCurrentHostId();
        ExportCmd cmd = ExportCmd.builder()
                .sourceType(request.getSourceType())
                .sourceId(request.getSourceId())
                .templateVersionId(request.getTemplateVersionId())
                .format(request.getFormat())
                .overrideValues(request.getOverrideValues())
                .build();

        ExportedDocumentResponse response = documentExportService.export(cmd, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Xuất tài liệu thành công", response));
    }

    @PostMapping("/preview")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Xem trước tài liệu đã điền (UC79)")
    public ResponseEntity<ApiResponse<DocumentPreviewResponse>> previewDocument(
            @Valid @RequestBody PreviewDocumentRequest request) {
        UUID hostId = getCurrentHostId();
        ExportCmd cmd = ExportCmd.builder()
                .sourceType(request.getSourceType())
                .sourceId(request.getSourceId())
                .templateVersionId(request.getTemplateVersionId())
                .format("PDF")
                .overrideValues(request.getOverrideValues())
                .build();

        DocumentPreviewResponse response = documentExportService.preview(cmd, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Tạo bản xem trước thành công", response));
    }

    @GetMapping("/preview/{previewToken}")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Đọc luồng nhị phân bản xem trước PDF (UC79)")
    public ResponseEntity<byte[]> streamPreviewPdf(@PathVariable("previewToken") String previewToken) {
        UUID hostId = getCurrentHostId();
        byte[] pdfBytes = previewSessionManager.getPdfBytes(previewToken, hostId);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"preview.pdf\"")
                .body(pdfBytes);
    }

    @GetMapping("/{documentId}/download")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Tải tệp tài liệu đã xuất")
    public ResponseEntity<byte[]> downloadExportedDocument(@PathVariable("documentId") UUID documentId) {
        UUID hostId = getCurrentHostId();
        ExportedDocument doc = documentExportService.getExportedDocumentDetail(documentId, hostId);
        byte[] bytes = documentExportService.downloadExportedDocument(documentId, hostId);

        String filename = doc.getFileName();
        MediaType mediaType = "DOCX".equalsIgnoreCase(doc.getFormat())
                ? MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                : MediaType.APPLICATION_PDF;

        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + encodedFilename + "\"; filename*=UTF-8''" + encodedFilename)
                .body(bytes);
    }

    @GetMapping("/history")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Tra cứu lịch sử tài liệu đã xuất theo đối tượng nguồn")
    public ResponseEntity<ApiResponse<List<ExportedDocumentResponse>>> getHistory(
            @RequestParam("sourceType") TemplateType sourceType,
            @RequestParam("sourceId") UUID sourceId) {
        UUID hostId = getCurrentHostId();
        List<ExportedDocumentResponse> history = documentExportService.getExportHistory(sourceType, sourceId, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy lịch sử xuất thành công", history));
    }

    @GetMapping("/{documentId}")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Xem chi tiết bản ghi tài liệu đã xuất & snapshot dữ liệu")
    public ResponseEntity<ApiResponse<ExportedDocumentResponse>> getDocumentDetail(
            @PathVariable("documentId") UUID documentId) {
        UUID hostId = getCurrentHostId();
        ExportedDocument doc = documentExportService.getExportedDocumentDetail(documentId, hostId);

        ExportedDocumentResponse response = ExportedDocumentResponse.builder()
                .id(doc.getId())
                .templateVersionId(doc.getUsedVersion() != null ? doc.getUsedVersion().getId() : null)
                .templateName(doc.getUsedVersion() != null && doc.getUsedVersion().getTemplate() != null ? doc.getUsedVersion().getTemplate().getName() : "Mẫu tài liệu")
                .versionNo(doc.getUsedVersion() != null ? doc.getUsedVersion().getVersionNo() : 1)
                .fileName(doc.getFileName())
                .fileUrl(doc.getFileUrl())
                .downloadUrl("/api/v1/documents/" + doc.getId() + "/download")
                .format(doc.getFormat())
                .fileSize(doc.getFileSize())
                .generatedAt(doc.getGeneratedAt())
                .dataSnapshot(doc.getDataSnapshot())
                .build();

        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy chi tiết tài liệu thành công", response));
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
