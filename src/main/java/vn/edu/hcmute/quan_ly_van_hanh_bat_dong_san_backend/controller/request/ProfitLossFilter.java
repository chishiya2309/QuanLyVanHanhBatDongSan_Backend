package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.UUID;

public record ProfitLossFilter(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
        UUID areaId, UUID buildingId, UUID roomId, Sort sort, Order order,
        Integer buildingPage, Integer roomPage, Integer groupSize) {

    public enum Sort { REVENUE, EXPENSE, PROFIT, PROFIT_MARGIN }
    public enum Order { ASC, DESC }
    public enum Metric { REVENUE, EXPENSE, PROFIT, PROFIT_MARGIN, UNKNOWN }
}
