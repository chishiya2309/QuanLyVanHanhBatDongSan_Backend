package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.dto;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model.*;
public record ProvisionalSummaryDto(ProvisionalSummaryStatus status, String displayLabel,
        @io.swagger.v3.oas.annotations.media.Schema(nullable=true,description="VND có dấu; null khi INSUFFICIENT_DATA") Long totalAmount,
        int calculatedItemsCount, int missingItemsCount) {
    public static ProvisionalSummaryDto from(ProvisionalPeriodSummary s) {
        return new ProvisionalSummaryDto(s.status(), s.label(), s.totalCalculatedAmount(), s.calculatedCount(), s.missingCount());
    }
}
