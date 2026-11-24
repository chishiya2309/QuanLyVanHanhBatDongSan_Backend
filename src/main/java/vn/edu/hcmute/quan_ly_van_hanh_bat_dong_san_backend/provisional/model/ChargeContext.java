package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model;
import java.math.BigDecimal;
public record ChargeContext(BigDecimal rate, BigDecimal quantity, BigDecimal consumption,
        BigDecimal prorateFactor, Long manualAmount) {}
