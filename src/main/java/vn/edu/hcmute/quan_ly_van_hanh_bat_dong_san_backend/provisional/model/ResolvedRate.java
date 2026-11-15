package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import java.time.LocalDate;
import java.util.*;
public record ResolvedRate(Long unitPrice, ChargeMethod method, Boolean prorate, LocalDate basisDate,
        List<UUID> revisionIds, String pricingSource) {
    public ResolvedRate { revisionIds = List.copyOf(revisionIds); }
}
