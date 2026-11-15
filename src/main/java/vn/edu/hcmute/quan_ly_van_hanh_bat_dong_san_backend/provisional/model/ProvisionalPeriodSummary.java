package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model;
public record ProvisionalPeriodSummary(ProvisionalSummaryStatus status, Long totalCalculatedAmount,
        int calculatedCount, int missingCount, String label) {}
