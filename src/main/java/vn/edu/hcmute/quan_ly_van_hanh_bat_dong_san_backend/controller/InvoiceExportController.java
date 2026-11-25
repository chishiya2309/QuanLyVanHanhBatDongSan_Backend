package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceExportService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceExportService.*;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/invoices")
@RequiredArgsConstructor
@Tag(name = "Invoice Export", description = "Xuất hóa đơn PDF/DOCX/ZIP và xem trước bản nháp (UC53)")
public class InvoiceExportController {

    private final InvoiceExportService invoiceExportService;

    @PostMapping("/host/{invoiceId}/export")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Host xuất hóa đơn PDF hoặc DOCX (UC53)")
    public ResponseEntity<ApiResponse<ExportResult>> exportForHost(
            @PathVariable UUID invoiceId,
            @RequestBody(required = false) ExportRequest request) {
        ExportResult result = invoiceExportService.exportSingle(AccountRole.HOST, invoiceId, request);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Xuất hóa đơn thành công", result));
    }

    @PostMapping("/host/{invoiceId}/preview")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Host xem trước bản in hóa đơn hoặc bản nháp có dấu chìm (UC53 4a)")
    public ResponseEntity<ApiResponse<DocumentPreviewResponse>> previewForHost(
            @PathVariable UUID invoiceId,
            @RequestParam(required = false) UUID templateVersionId) {
        DocumentPreviewResponse response = invoiceExportService.preview(invoiceId, templateVersionId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Tạo bản xem trước hóa đơn thành công", response));
    }

    @GetMapping("/host/preview/{previewToken}")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Đọc luồng PDF bản xem trước hóa đơn (UC53)")
    public ResponseEntity<byte[]> streamPreview(@PathVariable String previewToken) {
        byte[] bytes = invoiceExportService.streamPreview(previewToken);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"invoice-preview.pdf\"")
                .body(bytes);
    }

    @PostMapping("/host/export/batch")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Host xuất hàng loạt tối đa 50 hóa đơn ra tệp ZIP (UC53 2a)")
    public ResponseEntity<ApiResponse<BatchExportResult>> exportBatchForHost(
            @RequestBody BatchExportRequest request) {
        BatchExportResult result = invoiceExportService.exportBatchZip(request);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Xuất hàng loạt hóa đơn thành công", result));
    }

    @GetMapping("/host/export/batch/download")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Host tải tệp ZIP xuất hàng loạt hóa đơn (UC53)")
    public ResponseEntity<byte[]> downloadBatchZip(@RequestParam("key") String batchKey) {
        DownloadPayload payload = invoiceExportService.downloadBatchZip(batchKey);
        return fileResponse(payload);
    }

    @GetMapping("/host/exported-documents/{documentId}/download")
    @PreAuthorize("hasRole('HOST')")
    @Operation(summary = "Host tải tệp hóa đơn đã xuất (UC53)")
    public ResponseEntity<byte[]> downloadForHost(@PathVariable UUID documentId) {
        DownloadPayload payload = invoiceExportService.downloadExportedDocument(AccountRole.HOST, documentId);
        return fileResponse(payload);
    }

    @PostMapping("/customer/{invoiceId}/export")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Customer xuất hóa đơn PDF (UC53 1a)")
    public ResponseEntity<ApiResponse<ExportResult>> exportForCustomer(
            @PathVariable UUID invoiceId) {
        ExportResult result = invoiceExportService.exportSingle(AccountRole.CUSTOMER, invoiceId, new ExportRequest(null, "PDF"));
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Xuất hóa đơn thành công", result));
    }

    @GetMapping("/customer/exported-documents/{documentId}/download")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Customer tải tệp PDF hóa đơn của chính mình (UC53)")
    public ResponseEntity<byte[]> downloadForCustomer(@PathVariable UUID documentId) {
        DownloadPayload payload = invoiceExportService.downloadExportedDocument(AccountRole.CUSTOMER, documentId);
        return fileResponse(payload);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiResponse<Object>> handleFailure(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
                .cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(error.getStatusCode().value(), error.getReason(), null));
    }

    private ResponseEntity<byte[]> fileResponse(DownloadPayload payload) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(payload.contentType()));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(payload.fileName(), StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(payload.bytes());
    }
}
