package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerRequests.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinanceFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerPage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.FundingAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashLedgerService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.FinanceReportReader;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cash-ledger")
@PreAuthorize("hasRole('HOST')")
@RequiredArgsConstructor
public class CashLedgerController {
    private final CashLedgerService entries;
    private final FinanceReportReader reportReader;
    private final FundingAccess access;

    public record Confirmation(UUID entryId) {}

    @GetMapping
    public ResponseEntity<ApiResponse<CashLedgerPage>> entries(@ModelAttribute FinanceFilter filter,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID entryId) {
        var data = reportReader.entries(access.requireHost(), filter, page, size, entryId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Đã tải sổ thu chi.", data));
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

