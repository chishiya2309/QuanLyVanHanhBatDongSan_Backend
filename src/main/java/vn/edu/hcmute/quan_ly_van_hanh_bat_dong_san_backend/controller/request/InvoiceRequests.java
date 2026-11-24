package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class InvoiceRequests {
    public record DraftRequest(@NotNull UUID periodId) {}
    public record IssueRequest(@NotNull LocalDate dueDate) {}
    public record Request(@NotNull BigDecimal amount, @NotNull UUID fundingSourceId, @NotNull Instant paidAt,
                          @NotNull BigDecimal expectedRemaining, @Size(max = 500) String note) {}

    private InvoiceRequests() {}
}
