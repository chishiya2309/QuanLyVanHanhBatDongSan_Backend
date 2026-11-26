package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService.ManualLine;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService.ConfirmedPaymentMode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class InvoiceRequests {
    public record DraftRequest(@NotNull UUID periodId, LocalDate dueDate, Boolean confirmPastDue) {}

    public record IssueRequest(
        LocalDate dueDate,
        Boolean confirmPastDue,
        @PositiveOrZero Long version,
        String sourceFingerprint,
        @Size(max = 500) String pastDueReason,
        Boolean sendNotification,
        ConfirmedPaymentMode confirmedPaymentMode
    ) {
        public IssueRequest(LocalDate dueDate, Boolean confirmPastDue) {
            this(dueDate, confirmPastDue, null, null, null, null, null);
        }
    }

    public record BatchIssuePreviewRequest(@NotNull @Size(min = 1, max = 100) List<@NotNull UUID> invoiceIds) {}

    public record BatchIssueItemRequest(
        @NotNull UUID invoiceId,
        LocalDate dueDate,
        Boolean confirmPastDue,
        @PositiveOrZero Long version,
        String sourceFingerprint,
        @Size(max = 500) String pastDueReason,
        ConfirmedPaymentMode confirmedPaymentMode
    ) {}

    public record BatchIssueRequest(
        @NotNull @Size(min = 1, max = 100) List<@NotNull UUID> invoiceIds,
        Boolean confirmPastDue,
        @Size(max = 500) String pastDueReason,
        Boolean sendNotification,
        ConfirmedPaymentMode confirmedPaymentMode,
        @Size(max = 100) List<@Valid @NotNull BatchIssueItemRequest> items
    ) {}

    public record BatchRequest(@NotNull @Size(min = 1, max = 100) List<@NotNull UUID> periodIds) {}
    public record RecalculateRequest(@NotNull @PositiveOrZero Long version, @NotBlank String sourceFingerprint) {}
    public record EditRequest(@NotNull @PositiveOrZero Long version, LocalDate dueDate, Boolean confirmPastDue,
                              @Size(max = 100) List<@Valid @NotNull ManualLine> manualLines,
                              @Size(max = 100) List<@NotNull UUID> removeManualLineIds,
                              @Size(max = 500) String reason) {}
    public record RentWaiverRequest(@NotNull Boolean active, @NotBlank @Size(max = 500) String reason) {}
    public record PaymentTermRequest(@PositiveOrZero Integer paymentTermDays) {}
    public record Request(@NotNull BigDecimal amount, @NotNull UUID fundingSourceId, @NotNull Instant paidAt,
                          @NotNull BigDecimal expectedRemaining, @Size(max = 500) String note) {}

    private InvoiceRequests() {}
}
