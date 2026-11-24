package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository.ExtensionRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.OccupancyReportRepository.LeasePeriod;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

final class OccupancyLeasePeriods {
    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private OccupancyLeasePeriods() {}

    static Map<UUID, List<Period>> load(OccupancyReportRepository repository, UUID hostId,
                                        Collection<UUID> rooms, LocalDate asOfDate, Instant now) {
        var rows = repository.leasePeriods(hostId, rooms, asOfDate, now);
        var contracts = rows.stream().map(LeasePeriod::getContractId).distinct().toList();
        if (contracts.isEmpty()) {
            return Map.of();
        }
        var extensions = repository.extensions(hostId, contracts).stream()
                .collect(Collectors.groupingBy(ExtensionRow::getContractId));
        return rows.stream().map(row -> new Period(row, extensions.getOrDefault(row.getContractId(), List.of()), now))
                .collect(Collectors.groupingBy(period -> period.row().getRoomId()));
    }

    record Period(LeasePeriod row, List<ExtensionRow> extensions, boolean valid, LocalDate currentEnd) {
        Period(LeasePeriod row, List<ExtensionRow> extensions, Instant now) {
            this(row, extensions, valid(row, extensions), effectiveEnd(row, extensions, now));
        }

        private static boolean valid(LeasePeriod row, List<ExtensionRow> extensions) {
            if (row.getEndDate() == null || row.getEndDate().isBefore(row.getStartDate())
                    || row.getToDate() != null && row.getToDate().isBefore(row.getFromDate())
                    || row.getStatus() == RentalStatus.TERMINATED && row.getEndedAt() == null
                    || row.getEndedAt() != null && row.getEndedAt().isBefore(row.getStartDate())) {
                return false;
            }
            var end = extensions.isEmpty() ? row.getEndDate() : extensions.getFirst().getOldEndDate();
            if (end.isBefore(row.getStartDate())) {
                return false;
            }
            for (var extension : extensions) {
                if (!extension.getOldEndDate().equals(end) || !extension.getNewEndDate().isAfter(end)) {
                    return false;
                }
                end = extension.getNewEndDate();
            }
            return end.equals(row.getEndDate());
        }

        private static LocalDate effectiveEnd(LeasePeriod row, List<ExtensionRow> extensions, Instant cutoff) {
            var end = extensions.isEmpty() ? row.getEndDate() : extensions.getFirst().getOldEndDate();
            for (var extension : extensions) {
                if (extension.getRecordedAt().isAfter(cutoff)) {
                    break;
                }
                end = extension.getNewEndDate();
            }
            return end;
        }

        boolean assignmentStarted(LocalDate day) {
            return !day.isBefore(row.getStartDate()) && !day.isBefore(row.getFromDate())
                    && (row.getTransferDate() == null || day.isBefore(row.getTransferDate()));
        }

        boolean current(LocalDate day) {
            return row.getStatus() == RentalStatus.ACTIVE && valid && assignmentStarted(day)
                    && withinEnd(day, currentEnd);
        }

        boolean historical(LocalDate day, Instant cutoff) {
            return valid && assignmentStarted(day) && !row.getContractCreatedAt().isAfter(cutoff)
                    && withinEnd(day, effectiveEnd(row, extensions, cutoff));
        }

        private boolean withinEnd(LocalDate day, LocalDate end) {
            return end != null && !day.isAfter(end)
                    && (row.getEndedAt() == null || !day.isAfter(row.getEndedAt()))
                    && (row.getToDate() == null || !day.isAfter(row.getToDate()));
        }
    }
}
