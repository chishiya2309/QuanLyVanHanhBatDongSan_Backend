package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CashLedgerRequests {
    private CashLedgerRequests() {}

    public enum Method { CASH, BANK_TRANSFER, PAYOS, OTHER }

    public record Payment(@NotNull UUID sourceId, @Positive long amount, @NotNull Method method,
                          @NotNull Instant occurredAt, @Size(max = 500) String note) {}

    public record DepositPayment(
            @NotNull UUID sourceId,
            @NotNull @Positive Long amount,
            @NotNull Method method,
            @NotNull Instant occurredAt,
            @Size(max = 500) String note,
            @Size(max = 128) String idempotencyKey
    ) {
        public Payment toPayment() {
            return new Payment(sourceId, amount, method, occurredAt, note);
        }

        public String resolveIdempotencyKey(String fallbackPrefix, UUID targetId) {
            return (idempotencyKey != null && !idempotencyKey.isBlank())
                    ? idempotencyKey.trim()
                    : fallbackPrefix + "-" + targetId;
        }
    }

    public record Manual(
            @NotNull UUID sourceId,
            @NotNull(message = "Số tiền giao dịch phải lớn hơn 0 VND")
            @Positive(message = "Số tiền giao dịch phải lớn hơn 0 VND")
            Long amount,
            @NotNull Method method,
            @NotNull Instant occurredAt,
            @NotBlank @Size(max = 40) String category,
            String direction,
            UUID areaId,
            UUID buildingId,
            UUID roomId,
            @Size(max = 500) String note,
            List<UUID> attachmentIds,
            boolean confirmOverdraft
    ) {}

    public record Transfer(@NotNull UUID fromSourceId, @NotNull UUID toSourceId, @Positive long amount,
                           @NotNull Method method, @NotNull Instant occurredAt, @Size(max = 500) String note) {}

    public record Correction(@NotNull @PositiveOrZero Long replacementAmount, @NotBlank @Size(max = 500) String reason) {}
}

