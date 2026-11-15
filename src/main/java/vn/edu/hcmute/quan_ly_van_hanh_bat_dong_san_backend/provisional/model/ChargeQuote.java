package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
public record ChargeQuote(String itemCode, String itemName, ChargeMethod method, String unit,
        ChargeContext context, ResolvedRate resolvedRate, Long amount, ItemChargeStatus status, String missingReason) {}
