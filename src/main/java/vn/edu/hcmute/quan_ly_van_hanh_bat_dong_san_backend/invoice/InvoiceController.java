package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.invoice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/invoices")
@RequiredArgsConstructor
public class InvoiceController {
    private final InvoiceIssuanceService issuance;
    private final InvoiceQueryService queries;

    public record Filters(Integer page, UUID buildingId, UUID roomId, YearMonth month,
                          Lifecycle lifecycle, PaymentStatus paymentStatus, Boolean overdue, String q) {}
    public enum Lifecycle { DRAFT, ISSUED }
    public enum PaymentStatus { UNPAID, PARTIALLY_PAID, PAID }
    public record DraftRequest(@NotNull UUID periodId) {}
    public record IssueRequest(@NotNull LocalDate dueDate) {}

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
    public ResponseEntity<?> hostList(@ModelAttribute Filters filters) {
        return ok(queries.list(AccountRole.HOST, filters));
    }

    @GetMapping("/customer")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<?> customerList(@RequestParam(defaultValue = "0") int page) {
        return ok(queries.list(AccountRole.CUSTOMER, new Filters(page, null, null, null, null, null, null, null)));
    }

    @GetMapping("/host/{invoiceId}")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> hostDetail(@PathVariable UUID invoiceId) {
        return ok(queries.detail(AccountRole.HOST, invoiceId));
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
            .body(new ApiResponse<>(error.getStatusCode().value(), error.getReason(), null));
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
