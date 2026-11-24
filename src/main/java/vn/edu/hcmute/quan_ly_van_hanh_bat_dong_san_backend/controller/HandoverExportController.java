package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.DocumentMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExportDocumentRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PreviewDocumentRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentExportOptionsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExportedDocumentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.TemplateType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ExportCmd;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.DocumentExportService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rental-contracts/{contractId}/handovers")
@RequiredArgsConstructor
@Tag(name = "Handover Export", description = "Xuất biên bản bàn giao nhận/trả phòng (UC35)")
public class HandoverExportController {

    private final DocumentExportService documentExportService;

    @GetMapping("/{reportId}/export-options")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Lấy tùy chọn và dữ liệu chuẩn bị xuất biên bản bàn giao (UC35)")
    public ResponseEntity<ApiResponse<DocumentExportOptionsResponse>> getHandoverExportOptions(
            @PathVariable("contractId") UUID contractId,
            @PathVariable("reportId") UUID reportId) {
        UUID hostId = getCurrentHostId();
        DocumentExportOptionsResponse response = documentExportService.getExportOptions(TemplateType.HANDOVER, reportId, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy tùy chọn xuất biên bản bàn giao thành công", response));
    }

    @PostMapping("/{reportId}/export")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Xuất biên bản bàn giao chính thức (UC35 / UC78)")
    public ResponseEntity<ApiResponse<ExportedDocumentResponse>> exportHandover(
            @PathVariable("contractId") UUID contractId,
            @PathVariable("reportId") UUID reportId,
            @Valid @RequestBody(required = false) ExportDocumentRequest request) {
        UUID hostId = getCurrentHostId();
        ExportCmd cmd = ExportCmd.builder()
                .sourceType(TemplateType.HANDOVER)
                .sourceId(reportId)
                .templateVersionId(request != null ? request.getTemplateVersionId() : null)
                .format(request != null && request.getFormat() != null ? request.getFormat() : "PDF")
                .overrideValues(request != null ? request.getOverrideValues() : null)
                .build();

        ExportedDocumentResponse response = documentExportService.export(cmd, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Xuất biên bản bàn giao thành công", response));
    }

    @PostMapping("/{reportId}/preview")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Xem trước biên bản bàn giao (UC35 / UC79)")
    public ResponseEntity<ApiResponse<DocumentPreviewResponse>> previewHandover(
            @PathVariable("contractId") UUID contractId,
            @PathVariable("reportId") UUID reportId,
            @RequestBody(required = false) PreviewDocumentRequest request) {
        UUID hostId = getCurrentHostId();
        ExportCmd cmd = ExportCmd.builder()
                .sourceType(TemplateType.HANDOVER)
                .sourceId(reportId)
                .templateVersionId(request != null ? request.getTemplateVersionId() : null)
                .format("PDF")
                .overrideValues(request != null ? request.getOverrideValues() : null)
                .build();

        DocumentPreviewResponse response = documentExportService.preview(cmd, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Tạo bản xem trước biên bản bàn giao thành công", response));
    }

    @GetMapping("/{reportId}/exported-documents")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Lịch sử các lần xuất biên bản bàn giao")
    public ResponseEntity<ApiResponse<List<ExportedDocumentResponse>>> getHandoverExportHistory(
            @PathVariable("contractId") UUID contractId,
            @PathVariable("reportId") UUID reportId) {
        UUID hostId = getCurrentHostId();
        List<ExportedDocumentResponse> list = documentExportService.getExportHistory(TemplateType.HANDOVER, reportId, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy lịch sử xuất biên bản bàn giao thành công", list));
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
