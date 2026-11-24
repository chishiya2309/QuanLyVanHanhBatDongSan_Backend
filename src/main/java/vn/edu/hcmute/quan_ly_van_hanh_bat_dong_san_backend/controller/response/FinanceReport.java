package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinanceFilter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record FinanceReport(BigDecimal totalIn, BigDecimal totalOut, BigDecimal cashFlow,
                            BigDecimal transferIn, BigDecimal transferOut, String granularity,
                            FinanceFilter filter, List<TimePoint> byDay, List<TimePoint> byMonth,
                            List<Group> byArea, List<Group> byBuilding, List<Group> byRoom,
                            List<Group> byCategory, List<Group> bySource, List<Group> composition,
                            String emptyMessage) {
    public record TimePoint(LocalDate at, BigDecimal totalIn, BigDecimal totalOut, BigDecimal cashFlow,
                            BigDecimal transferIn, BigDecimal transferOut, FinanceFilter drillDown) {}
    public record Group(String key, String label, BigDecimal totalIn, BigDecimal totalOut, BigDecimal cashFlow,
                        BigDecimal transferIn, BigDecimal transferOut, FinanceFilter drillDown) {}
}

