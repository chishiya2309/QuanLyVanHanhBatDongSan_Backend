package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerRequests.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashVoucherExportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialLedgerFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerDetailResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerPage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashVoucherDtos.CashVoucherExportOptionsResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashVoucherDtos.CashVoucherExportResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DocumentPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ManualCashDtos.ManualCashConfirmationResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ManualCashDtos.ManualCashInitResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ManualCashDtos.StagedAttachmentResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.FundingAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashLedgerQueryService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashLedgerService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashVoucherExportService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ManualCashService;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cash-ledger")
@PreAuthorize("hasRole('HOST')")
@RequiredArgsConstructor
public class CashLedgerController {
    private final CashLedgerService entries;
    private final CashLedgerQueryService queryService;
    private final ManualCashService manualCashService;
    private final CashVoucherExportService voucherExportService;
    private final FundingAccess access;

    public record Confirmation(UUID entryId) {}

    @GetMapping
    @io.swagger.v3.oas.annotations.Operation(summary = "Tra cứu giao dịch Sổ thu chi (UC56)", description = """
            Tra cứu phân trang, lọc đa tiêu chí và tính toán 4 chỉ số tổng hợp đầu trang (Tổng thu, Tổng chi, Dòng tiền ròng, Lợi nhuận tạm tính).
            Bộ lọc financialImpact, financialCategoryCode và uncategorized dùng để truy vết báo cáo.
            """)
    public ResponseEntity<ApiResponse<CashLedgerPage>> entries(
            @ModelAttribute CashLedgerFilter filter,
            @RequestParam(required = false) List<String> transactionCategory,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) FinancialLedgerFilter.Impact financialImpact,
            @RequestParam(required = false) String financialCategoryCode,
            @RequestParam(defaultValue = "false") boolean uncategorized) {
        CashLedgerFilter normalized = (filter.categoryCodes().isEmpty() && transactionCategory != null && !transactionCategory.isEmpty())
                ? new CashLedgerFilter(filter.fromDate(), filter.toDate(), filter.direction(), transactionCategory,
                filter.sourceId(), filter.scopeType(), filter.areaId(), filter.buildingId(), filter.roomId(),
                filter.origin(), filter.affectsProfit(), filter.entryId(), filter.dimension(), filter.groupKey())
                : filter;
        var financial = new FinancialLedgerFilter(financialImpact, financialCategoryCode, uncategorized);
        var data = queryService.searchEntries(access.requireHostIdentity(), normalized, page, size,
                financial.active() ? financial : null);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Đã tải sổ thu chi.", data));
    }

    @GetMapping("/{entryId}")
    @io.swagger.v3.oas.annotations.Operation(summary = "Xem chi tiết giao dịch Sổ thu chi (UC56)")
    public ResponseEntity<ApiResponse<CashLedgerDetailResponse>> detail(@PathVariable UUID entryId) {
        var data = queryService.getEntryDetail(access.requireHostIdentity(), entryId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Đã tải chi tiết giao dịch.", data));
    }

    @GetMapping("/{entryId}/attachments/{attachmentId}/download")
    @io.swagger.v3.oas.annotations.Operation(summary = "Xem hoặc tải tệp chứng từ đính kèm (UC56)")
    public ResponseEntity<Resource> downloadAttachment(
            @PathVariable UUID entryId,
            @PathVariable UUID attachmentId,
            @RequestParam(defaultValue = "false") boolean inline) {
        var file = queryService.downloadAttachment(access.requireHostIdentity(), entryId, attachmentId, inline);
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(file.contentType()))
                .contentLength(file.fileSize())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(file.resource());
    }

    @PostMapping("/deposits/{id}/receipts")
    public ApiResponse<Confirmation> receiveDeposit(@RequestHeader(value = "Idempotency-Key", required = false) String key,
            @PathVariable UUID id, @Valid @RequestBody Payment request) {
        return confirmed(entries.receiveDeposit(key, id, request));
    }

    @PostMapping("/rental-contracts/{id}/receipts")
    @io.swagger.v3.oas.annotations.Operation(summary = "Hạch toán nhận tiền cọc cho hợp đồng thuê phòng (UC59)")
    public ApiResponse<Confirmation> receiveRentalDeposit(
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @PathVariable UUID id,
            @Valid @RequestBody Payment request) {
        return confirmed(entries.receiveRentalDeposit(key, id, request));
    }

    @PostMapping("/settlements/{id}/refunds")
    public ApiResponse<Confirmation> refundDeposit(@RequestHeader(value = "Idempotency-Key", required = false) String key,
            @PathVariable UUID id, @Valid @RequestBody Payment request) {
        return confirmed(entries.refundDeposit(key, id, request));
    }

    @PostMapping("/deposits/{id}/refunds")
    @io.swagger.v3.oas.annotations.Operation(summary = "Hạch toán hoàn tiền cọc khi hủy hợp đồng đặt cọc (UC59)")
    public ApiResponse<Confirmation> refundCancelledDeposit(
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @PathVariable UUID id,
            @Valid @RequestBody Payment request) {
        return confirmed(entries.refundCancelledDeposit(key, id, request));
    }

    @GetMapping("/manual/init")
    @io.swagger.v3.oas.annotations.Operation(summary = "Khởi tạo biểu mẫu ghi nhận thu chi thủ công (UC57)")
    public ResponseEntity<ApiResponse<ManualCashInitResponse>> initManualForm() {
        var data = manualCashService.initManualForm(access.requireHost());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Đã khởi tạo biểu mẫu thu chi thủ công.", data));
    }

    @PostMapping(value = "/manual/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @io.swagger.v3.oas.annotations.Operation(summary = "Tải lên tệp chứng từ tạm để xem trước (UC57)")
    public ResponseEntity<ApiResponse<List<StagedAttachmentResponse>>> stageManualAttachments(
            @RequestPart("files") List<MultipartFile> files) {
        var data = manualCashService.stageAttachments(access.requireHost(), files);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Đã tải lên chứng từ tạm.", data));
    }

    @GetMapping("/manual/attachments/{tempId}/preview")
    @io.swagger.v3.oas.annotations.Operation(summary = "Xem trước tệp chứng từ tạm (UC57)")
    public ResponseEntity<Resource> previewManualAttachment(@PathVariable UUID tempId) {
        var file = manualCashService.previewStagedAttachment(access.requireHost(), tempId);
        ContentDisposition disposition = ContentDisposition.inline()
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(file.contentType()))
                .contentLength(file.fileSize())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(file.resource());
    }

    @DeleteMapping("/manual/attachments/{tempId}")
    @io.swagger.v3.oas.annotations.Operation(summary = "Xóa một tệp chứng từ tạm khi gỡ khỏi biểu mẫu (UC57)")
    public ResponseEntity<ApiResponse<Void>> discardManualAttachment(@PathVariable UUID tempId) {
        manualCashService.discardStagedAttachments(access.requireHost(), List.of(tempId));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Đã xóa tệp chứng từ tạm.", null));
    }

    @DeleteMapping("/manual/attachments")
    @io.swagger.v3.oas.annotations.Operation(summary = "Dọn dẹp danh sách tệp chứng từ tạm khi hủy thao tác (UC57)")
    public ResponseEntity<ApiResponse<Void>> discardManualAttachments(@RequestBody List<UUID> tempIds) {
        manualCashService.discardStagedAttachments(access.requireHost(), tempIds);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Đã dọn dẹp chứng từ tạm.", null));
    }

    @PostMapping("/manual")
    @io.swagger.v3.oas.annotations.Operation(summary = "Ghi nhận giao dịch thu chi thủ công (UC57)")
    public ResponseEntity<ApiResponse<ManualCashConfirmationResponse>> manual(
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody Manual request) {
        var identity = access.requireHostIdentity();
        var data = manualCashService.createManualEntry(
                identity.principal().hostId(),
                identity.principal().accountId(),
                key,
                request
        );
        String msg = "IN".equals(data.direction())
                ? "Ghi nhận giao dịch thu tiền thủ công thành công."
                : "Ghi nhận giao dịch chi tiền thủ công thành công.";
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, msg, data));
    }

    @PostMapping("/transfers")
    public ApiResponse<Confirmation> transfer(@RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody Transfer request) {
        return confirmed(entries.transfer(key, request));
    }

    @PostMapping("/{id}/corrections")
    public ApiResponse<Confirmation> correct(@RequestHeader(value = "Idempotency-Key", required = false) String key,
            @PathVariable UUID id, @Valid @RequestBody Correction request) {
        return confirmed(entries.correct(key, id, request));
    }

    @GetMapping("/{entryId}/export-options")
    @io.swagger.v3.oas.annotations.Operation(summary = "Lấy tùy chọn mẫu biểu xuất phiếu thu/chi (UC60)")
    public ResponseEntity<ApiResponse<CashVoucherExportOptionsResponse>> getVoucherExportOptions(
            @PathVariable UUID entryId) {
        var data = voucherExportService.getExportOptions(access.requireHostIdentity(), entryId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Đã tải danh sách mẫu biểu chứng từ.", data));
    }

    @PostMapping("/{entryId}/preview")
    @io.swagger.v3.oas.annotations.Operation(summary = "Xem trước phiếu thu/chi PDF tạm thời có watermark (UC60)")
    public ResponseEntity<ApiResponse<DocumentPreviewResponse>> previewVoucher(
            @PathVariable UUID entryId,
            @RequestBody(required = false) CashVoucherExportRequest request) {
        var data = voucherExportService.preview(access.requireHostIdentity(), entryId, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Tạo bản xem trước chứng từ thành công.", data));
    }

    @PostMapping("/{entryId}/export")
    @io.swagger.v3.oas.annotations.Operation(summary = "Xuất chính thức phiếu thu hoặc phiếu chi (UC60)")
    public ResponseEntity<ApiResponse<CashVoucherExportResponse>> exportVoucher(
            @PathVariable UUID entryId,
            @RequestBody(required = false) CashVoucherExportRequest request) {
        var data = voucherExportService.export(access.requireHostIdentity(), entryId, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Xuất chứng từ thành công.", data));
    }

    @GetMapping("/vouchers/{documentId}/download")
    @io.swagger.v3.oas.annotations.Operation(summary = "Xem hoặc tải tệp phiếu thu/chi đã xuất (UC60)")
    public ResponseEntity<byte[]> downloadVoucher(
            @PathVariable UUID documentId,
            @RequestParam(defaultValue = "false") boolean inline) {
        var file = voucherExportService.download(access.requireHostIdentity(), documentId, inline);
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(file.contentType()))
                .contentLength(file.fileSize())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(file.bytes());
    }

    private static ApiResponse<Confirmation> confirmed(UUID id) {
        return new ApiResponse<>(200, "Đã xác nhận giao dịch.", new Confirmation(id));
    }
}

