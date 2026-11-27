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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialLedgerFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerDetailResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerPage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.FundingAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashLedgerQueryService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashLedgerService;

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

    @PostMapping("/settlements/{id}/refunds")
    public ApiResponse<Confirmation> refundDeposit(@RequestHeader(value = "Idempotency-Key", required = false) String key,
            @PathVariable UUID id, @Valid @RequestBody Payment request) {
        return confirmed(entries.refundDeposit(key, id, request));
    }

    @PostMapping("/manual")
    public ApiResponse<Confirmation> manual(@RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody Manual request) {
        return confirmed(entries.manual(key, request));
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

    private static ApiResponse<Confirmation> confirmed(UUID id) {
        return new ApiResponse<>(200, "Đã xác nhận giao dịch.", new Confirmation(id));
    }
}

