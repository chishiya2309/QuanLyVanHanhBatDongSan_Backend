package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record FinanceFilter(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
        UUID areaId, UUID buildingId, UUID roomId, UUID sourceId,
        List<String> transactionCategory, String dimension, String groupKey) {
    public FinanceFilter {
        transactionCategory = transactionCategory == null ? List.of() : List.copyOf(transactionCategory);
    }

    public FinanceFilter drillDown(LocalDate from, LocalDate to, String group, String key) {
        return new FinanceFilter(from, to, areaId, buildingId, roomId, sourceId, transactionCategory, group, key);
    }
}

