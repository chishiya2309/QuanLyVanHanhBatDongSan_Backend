package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceRequests.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CashPaymentFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.InvoiceIssuanceFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.InvoiceFilters;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashPaymentService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService.BatchIssueCommand;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService.BatchIssueItemCommand;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService.IssuanceResult;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService.IssueCommand;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceQueryService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PublicPaymentLinkService;

import java.math.BigDecimal;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/invoices")
@RequiredArgsConstructor
@Slf4j
public class InvoiceController {
    private final InvoiceIssuanceService issuance;
    private final InvoiceDraftService drafts;
    private final InvoiceQueryService queries;
    private final CashPaymentService cashPayments;
    private final PaymentProofService paymentProofs;
    private final PublicPaymentLinkService publicPaymentLinks;

    public record IssuedDetailResponse(
        Map<String, Object> invoice,
        List<InvoiceIssuanceService.Line> lines,
        List<Map<String, Object>> payments,
        PaymentQRService.Transfer transfer,
        boolean missingSnapshot,
        IssuanceResult issuance
    ) {}

    @PostMapping("/host/drafts")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> draft(@Valid @RequestBody DraftRequest request) {
        var result = drafts.create(request.periodId(), request.dueDate(), Boolean.TRUE.equals(request.confirmPastDue()));
        return ok(result);
    }

    @GetMapping("/host/drafts/periods/{periodId}")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> draftDefaults(@PathVariable UUID periodId) {
        return ok(drafts.defaults(periodId));
    }

    @GetMapping("/host/drafts/schedule")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> draftSchedule(@RequestParam(required = false) UUID buildingId,
                                           @RequestParam(required = false) UUID roomId,
                                           @RequestParam(required = false) LocalDate from,
                                           @RequestParam(required = false) LocalDate to,
                                           @RequestParam(required = false) String status) {
        return ok(drafts.schedule(buildingId, roomId, from, to, status));
    }

    @PostMapping("/host/drafts/batch/preview")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> previewBatch(@Valid @RequestBody BatchRequest request) {
        return ok(drafts.preflight(request.periodIds()));
    }

    @PostMapping("/host/drafts/batch")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> draftBatch(@Valid @RequestBody BatchRequest request) {
        return ok(drafts.batch(request.periodIds()));
    }

    @PutMapping("/host/drafts/periods/{periodId}/rent-waiver")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> rentWaiver(@PathVariable UUID periodId, @Valid @RequestBody RentWaiverRequest request) {
        drafts.setRentWaiver(periodId, request.active(), request.reason());
        return ok(null);
    }

    @PutMapping("/host/contracts/{contractId}/payment-term")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> paymentTerm(@PathVariable UUID contractId, @Valid @RequestBody PaymentTermRequest request) {
        drafts.configurePaymentTerm(contractId, request.paymentTermDays());
        return ok(null);
    }

    @PatchMapping("/host/{invoiceId}/draft")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> editDraft(@PathVariable UUID invoiceId, @Valid @RequestBody EditRequest request) {
        return ok(drafts.edit(invoiceId, request.version(), request.dueDate(), Boolean.TRUE.equals(request.confirmPastDue()),
            request.manualLines(), request.removeManualLineIds(), request.reason()));
    }

    @GetMapping("/host/{invoiceId}/draft/recalculation")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> previewDraft(@PathVariable UUID invoiceId) {
        return ok(drafts.preview(invoiceId));
    }

    @PostMapping("/host/{invoiceId}/draft/recalculation")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> confirmDraft(@PathVariable UUID invoiceId, @Valid @RequestBody RecalculateRequest request) {
        return ok(drafts.confirm(invoiceId, request.version(), request.sourceFingerprint()));
    }

    @DeleteMapping("/host/{invoiceId}/draft")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> deleteDraft(@PathVariable UUID invoiceId, @RequestParam long version) {
        drafts.delete(invoiceId, version);
        return ok(null);
    }

    @GetMapping("/host/{invoiceId}/issue-review")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> issueReview(@PathVariable UUID invoiceId) {
        return ok(issuance.getIssuanceReview(invoiceId));
    }

    @PostMapping("/host/{invoiceId}/issue")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> issue(@PathVariable UUID invoiceId,
                                   @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
                                   @Valid @RequestBody IssueRequest request) {
        var result = issuance.issue(invoiceId, new IssueCommand(
            request.dueDate(),
            Boolean.TRUE.equals(request.confirmPastDue()),
            request.version(),
            request.sourceFingerprint(),
            request.pastDueReason(),
            request.sendNotification(),
            request.confirmedPaymentMode(),
            idempotencyKey
        ));
        var detail = queries.detail(AccountRole.HOST, invoiceId);
        return ok(new IssuedDetailResponse(detail.invoice(), detail.lines(), detail.payments(),
            detail.transfer(), detail.missingSnapshot(), result));
    }

    @GetMapping("/host/{invoiceId}/issue-status")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> issueStatus(@PathVariable UUID invoiceId) {
        return ok(issuance.getIssuanceStatus(invoiceId));
    }

    @PostMapping("/host/issue/batch-preview")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> previewBatchIssue(@Valid @RequestBody BatchIssuePreviewRequest request) {
        return ok(issuance.previewBatchIssue(request.invoiceIds()));
    }

    @PostMapping("/host/issue/batch")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> issueBatch(@RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
                                        @Valid @RequestBody BatchIssueRequest request) {
        var items = request.items() == null ? List.<BatchIssueItemCommand>of()
            : request.items().stream().map(item -> new BatchIssueItemCommand(
                item.invoiceId(), item.dueDate(), item.confirmPastDue(),
                item.version(), item.sourceFingerprint(), item.pastDueReason(), item.confirmedPaymentMode()))
            .toList();
        return ok(issuance.issueBatch(new BatchIssueCommand(
            request.invoiceIds(),
            Boolean.TRUE.equals(request.confirmPastDue()),
            request.pastDueReason(),
            request.sendNotification(),
            request.confirmedPaymentMode(),
            items,
            idempotencyKey
        )));
    }

    @GetMapping("/host")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> hostList(@ModelAttribute InvoiceFilters filters) {
        return ok(queries.list(AccountRole.HOST, filters));
    }

    @GetMapping("/customer")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<?> customerList(@RequestParam(defaultValue = "0") int page,
                                          @RequestParam(required = false) UUID roomId,
                                          @RequestParam(required = false) java.time.YearMonth month,
                                          @RequestParam(required = false) vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus paymentStatus,
                                          @RequestParam(required = false) Boolean debtOnly) {
        return ok(queries.list(AccountRole.CUSTOMER,
            new InvoiceFilters(page, null, roomId, month, null, paymentStatus, null, null, debtOnly)));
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
        return ok(queries.locations(AccountRole.HOST));
    }

    @GetMapping("/customer/locations")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<?> customerLocations() {
        return ok(queries.locations(AccountRole.CUSTOMER));
    }

    @GetMapping("/customer/{invoiceId}")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<?> customerDetail(@PathVariable UUID invoiceId) {
        return ok(queries.detail(AccountRole.CUSTOMER, invoiceId));
    }

    @GetMapping("/customer/{invoiceId}/vietqr")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<?> customerDynamicQr(@PathVariable UUID invoiceId,
                                               @RequestParam(required = false) BigDecimal amount) {
        return ok(paymentProofs.generateDynamicQr(invoiceId, amount));
    }

    @PostMapping(value = "/customer/{invoiceId}/payment-proofs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<?> submitCustomerProof(
            @PathVariable UUID invoiceId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) BigDecimal amount,
            @RequestParam(defaultValue = "false") boolean confirmMismatch,
            @RequestParam(defaultValue = "false") boolean replacePending
    ) {
        return ok(paymentProofs.submitProof(invoiceId, file, amount, confirmMismatch, replacePending));
    }

    @PostMapping("/host/{invoiceId}/public-payment-link")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<?> createPublicPaymentLink(@PathVariable UUID invoiceId) {
        return ok(publicPaymentLinks.createLink(invoiceId));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> failure(ResponseStatusException error) {
        String code = switch (error) {
            case CashPaymentFailure f -> f.getCode();
            case InvoiceIssuanceFailure f -> f.getCode();
            default -> null;
        };
        return ResponseEntity.status(error.getStatusCode()).cacheControl(org.springframework.http.CacheControl.noStore())
            .body(new ApiResponse<>(error.getStatusCode().value(), error.getReason(), null, code));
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
