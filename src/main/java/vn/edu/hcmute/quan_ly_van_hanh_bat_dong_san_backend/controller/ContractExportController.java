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
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Contract Export", description = "Xuất hợp đồng thuê và hợp đồng cọc (UC34)")
public class ContractExportController {

    private final DocumentExportService documentExportService;

    // --- RENTAL CONTRACT ENDPOINTS ---

    @GetMapping("/rental-contracts/{id}/export-options")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Lấy tùy chọn và dữ liệu chuẩn bị xuất hợp đồng thuê (UC34)")
    public ResponseEntity<ApiResponse<DocumentExportOptionsResponse>> getRentalExportOptions(
            @PathVariable("id") UUID id) {
        UUID hostId = getCurrentHostId();
        DocumentExportOptionsResponse response = documentExportService.getExportOptions(TemplateType.RENTAL_CONTRACT, id, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy tùy chọn xuất hợp đồng thuê thành công", response));
    }

    @PostMapping("/rental-contracts/{id}/export")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Xuất hợp đồng thuê chính thức (UC34 / UC78)")
    public ResponseEntity<ApiResponse<ExportedDocumentResponse>> exportRentalContract(
            @PathVariable("id") UUID id,
            @Valid @RequestBody(required = false) ExportDocumentRequest request) {
        UUID hostId = getCurrentHostId();
        ExportCmd cmd = ExportCmd.builder()
                .sourceType(TemplateType.RENTAL_CONTRACT)
                .sourceId(id)
                .templateVersionId(request != null ? request.getTemplateVersionId() : null)
                .format(request != null && request.getFormat() != null ? request.getFormat() : "PDF")
                .overrideValues(request != null ? request.getOverrideValues() : null)
                .build();

        ExportedDocumentResponse response = documentExportService.export(cmd, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Xuất hợp đồng thuê thành công", response));
    }

    @PostMapping("/rental-contracts/{id}/preview")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Xem trước hợp đồng thuê (UC34 / UC79)")
    public ResponseEntity<ApiResponse<DocumentPreviewResponse>> previewRentalContract(
            @PathVariable("id") UUID id,
            @RequestBody(required = false) PreviewDocumentRequest request) {
        UUID hostId = getCurrentHostId();
        ExportCmd cmd = ExportCmd.builder()
                .sourceType(TemplateType.RENTAL_CONTRACT)
                .sourceId(id)
                .templateVersionId(request != null ? request.getTemplateVersionId() : null)
                .format("PDF")
                .overrideValues(request != null ? request.getOverrideValues() : null)
                .build();

        DocumentPreviewResponse response = documentExportService.preview(cmd, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Tạo bản xem trước hợp đồng thuê thành công", response));
    }

    @GetMapping("/rental-contracts/{id}/exported-documents")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Lịch sử các lần xuất hợp đồng thuê")
    public ResponseEntity<ApiResponse<List<ExportedDocumentResponse>>> getRentalExportHistory(
            @PathVariable("id") UUID id) {
        UUID hostId = getCurrentHostId();
        List<ExportedDocumentResponse> list = documentExportService.getExportHistory(TemplateType.RENTAL_CONTRACT, id, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy lịch sử xuất hợp đồng thuê thành công", list));
    }

    // --- DEPOSIT CONTRACT ENDPOINTS ---

    @GetMapping("/deposit-contracts/{id}/export-options")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Lấy tùy chọn và dữ liệu chuẩn bị xuất hợp đồng cọc (UC34)")
    public ResponseEntity<ApiResponse<DocumentExportOptionsResponse>> getDepositExportOptions(
            @PathVariable("id") UUID id) {
        UUID hostId = getCurrentHostId();
        DocumentExportOptionsResponse response = documentExportService.getExportOptions(TemplateType.DEPOSIT_CONTRACT, id, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy tùy chọn xuất hợp đồng cọc thành công", response));
    }

    @PostMapping("/deposit-contracts/{id}/export")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Xuất hợp đồng đặt cọc chính thức (UC34 / UC78)")
    public ResponseEntity<ApiResponse<ExportedDocumentResponse>> exportDepositContract(
            @PathVariable("id") UUID id,
            @Valid @RequestBody(required = false) ExportDocumentRequest request) {
        UUID hostId = getCurrentHostId();
        ExportCmd cmd = ExportCmd.builder()
                .sourceType(TemplateType.DEPOSIT_CONTRACT)
                .sourceId(id)
                .templateVersionId(request != null ? request.getTemplateVersionId() : null)
                .format(request != null && request.getFormat() != null ? request.getFormat() : "PDF")
                .overrideValues(request != null ? request.getOverrideValues() : null)
                .build();

        ExportedDocumentResponse response = documentExportService.export(cmd, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Xuất hợp đồng đặt cọc thành công", response));
    }

    @PostMapping("/deposit-contracts/{id}/preview")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Xem trước hợp đồng đặt cọc (UC34 / UC79)")
    public ResponseEntity<ApiResponse<DocumentPreviewResponse>> previewDepositContract(
            @PathVariable("id") UUID id,
            @RequestBody(required = false) PreviewDocumentRequest request) {
        UUID hostId = getCurrentHostId();
        ExportCmd cmd = ExportCmd.builder()
                .sourceType(TemplateType.DEPOSIT_CONTRACT)
                .sourceId(id)
                .templateVersionId(request != null ? request.getTemplateVersionId() : null)
                .format("PDF")
                .overrideValues(request != null ? request.getOverrideValues() : null)
                .build();

        DocumentPreviewResponse response = documentExportService.preview(cmd, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Tạo bản xem trước hợp đồng đặt cọc thành công", response));
    }

    @GetMapping("/deposit-contracts/{id}/exported-documents")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Lịch sử các lần xuất hợp đồng đặt cọc")
    public ResponseEntity<ApiResponse<List<ExportedDocumentResponse>>> getDepositExportHistory(
            @PathVariable("id") UUID id) {
        UUID hostId = getCurrentHostId();
        List<ExportedDocumentResponse> list = documentExportService.getExportHistory(TemplateType.DEPOSIT_CONTRACT, id, hostId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy lịch sử xuất hợp đồng đặt cọc thành công", list));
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
