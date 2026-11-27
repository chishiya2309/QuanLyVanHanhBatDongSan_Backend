package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CashLedgerFilter(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
        String direction,
        List<String> categoryCodes,
        UUID sourceId,
        String scopeType,
        UUID areaId,
        UUID buildingId,
        UUID roomId,
        String origin,
        Boolean affectsProfit,
        UUID entryId,
        String dimension,
        String groupKey
) {
    public CashLedgerFilter {
        categoryCodes = categoryCodes == null ? List.of() : List.copyOf(categoryCodes);
    }

    public CashLedgerFilter withDates(LocalDate from, LocalDate to) {
        return new CashLedgerFilter(from, to, direction, categoryCodes, sourceId, scopeType,
                areaId, buildingId, roomId, origin, affectsProfit, entryId, dimension, groupKey);
    }
}
