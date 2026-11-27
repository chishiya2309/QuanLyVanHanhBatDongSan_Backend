package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class ManualCashDtos {
    private ManualCashDtos() {}

    public record CategoryOption(
            String code,
            String name,
            String direction,
            boolean affectsProfit
    ) {}

    public record FundingSourceOption(
            UUID id,
            String name,
            FundingType type,
            BigDecimal availableBalance
    ) {}

    public record ManualCashInitResponse(
            String idempotencyKey,
            List<CategoryOption> categories,
            List<FundingSourceOption> fundingSources
    ) {}

    public record StagedAttachmentResponse(
            UUID tempId,
            String fileName,
            String contentType,
            long fileSize,
            String previewUrl
    ) {}

    public record ManualCashConfirmationResponse(
            UUID entryId,
            String direction,
            long amount,
            boolean affectsProfit,
            BigDecimal resultingSourceBalance,
            int attachmentCount,
            String reversalHint
    ) {}
}
