package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.InvoiceFilters;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceRequests.DraftRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceRequests.IssueRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceRequests.Request;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CashPaymentFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashPaymentService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceQueryService;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/invoices")
@RequiredArgsConstructor
@Slf4j
public class InvoiceController {
    private final InvoiceIssuanceService issuance;
    private final InvoiceQueryService queries;
    private final CashPaymentService cashPayments;

    @PostMapping("/host/drafts")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> draft(@Valid @RequestBody DraftRequest request) {
        return ok(Map.of("invoiceId", issuance.draft(request.periodId())));
    }

    @PostMapping("/host/{invoiceId}/issue")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> issue(@PathVariable UUID invoiceId, @Valid @RequestBody IssueRequest request) {
        issuance.issue(invoiceId, request.dueDate());
        return ok(queries.detail(AccountRole.HOST, invoiceId));
    }

    @GetMapping("/host")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> hostList(@ModelAttribute InvoiceFilters filters) {
        return ok(queries.list(AccountRole.HOST, filters));
    }

    @GetMapping("/customer")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<?> customerList(@RequestParam(defaultValue = "0") int page) {
        return ok(queries.list(AccountRole.CUSTOMER, new InvoiceFilters(page, null, null, null, null, null, null, null)));
    }

    @GetMapping("/host/{invoiceId}")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> hostDetail(@PathVariable UUID invoiceId) {
        return ok(queries.detail(AccountRole.HOST, invoiceId));
    }

    @GetMapping("/host/{invoiceId}/cash-payment-context")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> cashPaymentContext(@PathVariable UUID invoiceId) {
        return ok(cashPayments.context(invoiceId));
    }

    @PostMapping("/host/{invoiceId}/cash-payments")
    @PreAuthorize("hasRole('HOST')")
    @io.swagger.v3.oas.annotations.security.SecurityRequirement(name = "csrfHeader")
    public ResponseEntity<?> cashPayment(@PathVariable UUID invoiceId,
                                         @RequestHeader(name = "Idempotency-Key", required = false) String key,
                                         @Valid @RequestBody Request request) {
        try {
            return ResponseEntity.status(201).cacheControl(org.springframework.http.CacheControl.noStore())
                .body(new ApiResponse<>(201, "Thành công", cashPayments.record(invoiceId, key, request)));
        } catch (DataAccessException | TransactionException | jakarta.persistence.PersistenceException error) {
            log.error("Cash payment transaction failed for invoice {}", invoiceId, error);
            return ResponseEntity.internalServerError().body(new ApiResponse<>(500,
                "Ghi nhận thanh toán không thành công do sự cố hệ thống. Dữ liệu công nợ chưa thay đổi, vui lòng thử lại sau.", null, "CASH_PAYMENT_PERSISTENCE_FAILURE"));
        }
    }

    @GetMapping("/host/locations")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> locations() {
        return ok(queries.locations());
    }

    @GetMapping("/customer/{invoiceId}")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<?> customerDetail(@PathVariable UUID invoiceId) {
        return ok(queries.detail(AccountRole.CUSTOMER, invoiceId));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> failure(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).cacheControl(org.springframework.http.CacheControl.noStore())
            .body(new ApiResponse<>(error.getStatusCode().value(), error.getReason(), null,
                error instanceof CashPaymentFailure failure ? failure.getCode() : null));
    }

    @ExceptionHandler(FundingFailure.class)
    ResponseEntity<?> paymentPolicyFailure(FundingFailure error) {
        return ResponseEntity.status(error.getStatus()).body(new ApiResponse<>(error.getStatus().value(),
            error.getMessage(), null, error.getCode()));
    }

    @ExceptionHandler(ProvisionalChargeException.class)
    ResponseEntity<?> sourceFailure(ProvisionalChargeException error) {
        return ResponseEntity.status(error.getStatus()).body(new ApiResponse<>(error.getStatus().value(),
            error.getMessage(), null, error.getCode()));
    }

    private ResponseEntity<?> ok(Object data) {
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
            .body(new ApiResponse<>(200, "Thành công", data));
    }
}
