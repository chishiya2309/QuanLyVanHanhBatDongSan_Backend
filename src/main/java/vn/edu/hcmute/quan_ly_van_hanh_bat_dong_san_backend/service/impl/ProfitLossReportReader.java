package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfitLossFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfitLossFilter.Metric;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfitLossFilter.Order;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfitLossFilter.Sort;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProfitLossReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProfitLossReport.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.ProfitLossRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.ProfitLossRepository.Group;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.ProfitLossRepository.Summary;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProfitLossReportReader {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final Summary EMPTY = new Summary(ZERO, ZERO, ZERO, 0, 0, ZERO, ZERO);
    private static final String ROOM_NOTE = "Chỉ số cấp phòng chưa bao gồm chi phí chung của tòa nhà và các khoản chi phí chưa phân bổ.";

    private final ProfitLossRepository reports;
    private final CashLedgerRepository ledger;
    private final Clock clock;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ProfitLossReport report(UUID host, ProfitLossFilter request) {
        LocalDate today = LocalDate.now(clock.withZone(ZONE));
        var filter = normalize(host, request, today);
        boolean daily = ChronoUnit.DAYS.between(filter.fromDate(), filter.toDate()) < 31;
        var groups = reports.groups(host, filter, start(filter), end(filter), daily).stream()
                .collect(Collectors.groupingBy(Group::dimension));
        var total = first(groups.getOrDefault("total", List.of()));
        var amounts = totals(total);
        var buildings = groups.getOrDefault("building", List.of()).stream()
                .map(row -> new Building(UUID.fromString(row.key()), row.label(), row.summary().directExpense(),
                        row.summary().expense().subtract(row.summary().directExpense()), totals(row.summary())))
                .sorted(buildingOrder(filter))
                .toList();
        var rooms = groups.getOrDefault("room", List.of()).stream()
                .map(row -> new Room(UUID.fromString(row.key()), row.buildingId(), row.label(),
                        row.summary().revenue(), row.summary().expense(),
                        row.summary().revenue().subtract(row.summary().expense())))
                .toList();
        var expenses = groups.getOrDefault("expense", List.of());
        boolean validShares = total.expense().signum() > 0
                && expenses.stream().noneMatch(row -> row.summary().expense().signum() < 0);
        var categories = expenses.stream().map(row -> new ExpenseCategory(row.key(),
                row.label() == null ? "Chưa phân loại" : row.label(), row.summary().expense(),
                validShares ? percent(row.summary().expense(), total.expense()) : null)).toList();
        var limitations = List.of(
                "Dữ liệu hiện tại chưa xác định được khoản cấn trừ cọc đủ điều kiện ghi nhận.",
                "Sổ thu chi hiện tại chưa liên kết khoản hoàn tiền với khoản doanh thu hoặc chi phí gốc.",
                "Bút toán chỉnh sửa hiện tại giữ ngày phát sinh gốc và chưa hỗ trợ chuyển sang kỳ khác.");
        var notes = new ArrayList<String>();
        if (total.unknown() > 0) {
            notes.add("Các giao dịch chưa xác định được bản chất được liệt kê riêng để đối chiếu.");
        }
        if (filter.roomId() != null) notes.add(ROOM_NOTE);
        return new ProfitLossReport(filter, daily ? "DAY" : "MONTH",
                total.revenue(), ZERO, total.expense(), ZERO,
                amounts.revenue(), amounts.expense(), amounts.profit(), amounts.profitMargin(),
                status(total, amounts.profit()), filter.roomId() == null ? null : amounts.profit(),
                periods(filter, daily, today, groups.getOrDefault("period", List.of())),
                slice(buildings, filter.buildingPage(), filter.groupSize()), slice(rooms, filter.roomPage(), filter.groupSize()),
                categories, new PageWindow(filter.buildingPage(), filter.groupSize(), buildings.size()),
                new PageWindow(filter.roomPage(), filter.groupSize(), rooms.size()), totals(first(groups.getOrDefault("unallocated", List.of()))),
                new Unknown(total.unknown(), total.unknownIn(), total.unknownOut()),
                "Cơ sở thực thu, thực chi phục vụ quản trị nội bộ.", total.unknown() > 0, limitations, List.copyOf(notes),
                total.recognized() == 0
                        ? "Chưa có dữ liệu doanh thu và chi phí được ghi nhận trong khoảng thời gian đã chọn." : null);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Details details(UUID host, ProfitLossFilter request, Metric metric, String categoryCode,
                           boolean unallocated, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new BadRequestException("Phân trang không hợp lệ.");
        }
        if (categoryCode != null) ledger.validateCategories(List.of(categoryCode));
        var filter = normalize(host, request, LocalDate.now(clock.withZone(ZONE)));
        var result = reports.details(host, filter, start(filter), end(filter), metric, categoryCode, unallocated, page, size);
        var amounts = totals(result.summary());
        var contribution = switch (metric) {
            case REVENUE -> amounts.revenue();
            case EXPENSE -> amounts.expense();
            case PROFIT, PROFIT_MARGIN -> amounts.profit();
            case UNKNOWN -> result.summary().unknownIn().add(result.summary().unknownOut());
        };
        return new Details(filter, metric, categoryCode, unallocated, page, size, result.totalElements(),
                contribution, amounts, "/api/v1/cash-ledger", result.entries());
    }

    private ProfitLossFilter normalize(UUID host, ProfitLossFilter request, LocalDate today) {
        var from = request.fromDate();
        var to = request.toDate();
        if (from == null && to == null) {
            from = today.withDayOfMonth(1).minusMonths(11);
            to = today;
        }
        if (from == null || to == null || from.isAfter(to) || from.getYear() < 1 || to.getYear() > 9999) {
            throw new BadRequestException("Khoảng thời gian báo cáo không hợp lệ.");
        }
        ledger.scope(host, request.areaId(), request.buildingId(), request.roomId());
        int buildingPage = request.buildingPage() == null ? 0 : request.buildingPage();
        int roomPage = request.roomPage() == null ? 0 : request.roomPage();
        int groupSize = request.groupSize() == null ? 100 : request.groupSize();
        if (buildingPage < 0 || roomPage < 0 || groupSize < 1 || groupSize > 100) {
            throw new BadRequestException("Phân trang nhóm không hợp lệ.");
        }
        return new ProfitLossFilter(from, to, request.areaId(), request.buildingId(), request.roomId(),
                request.sort() == null ? Sort.PROFIT : request.sort(),
                request.order() == null ? Order.DESC : request.order(), buildingPage, roomPage, groupSize);
    }

    private static <T> List<T> slice(List<T> rows, int page, int size) {
        int from = (int) Math.min((long) page * size, rows.size());
        int to = from + Math.min(size, rows.size() - from);
        return rows.subList(from, to);
    }

    private static List<TimePoint> periods(ProfitLossFilter filter, boolean daily, LocalDate today, List<Group> rows) {
        var values = rows.stream().collect(Collectors.toMap(Group::key, Group::summary));
        var periods = new ArrayList<TimePoint>();
        var bucket = daily ? filter.fromDate() : filter.fromDate().withDayOfMonth(1);
        while (!bucket.isAfter(filter.toDate())) {
            var last = daily ? bucket : YearMonth.from(bucket).atEndOfMonth();
            var from = bucket.isBefore(filter.fromDate()) ? filter.fromDate() : bucket;
            var to = last.isAfter(filter.toDate()) ? filter.toDate() : last;
            boolean partial = !daily && (!from.equals(bucket) || !to.equals(last) || !last.isBefore(today));
            periods.add(new TimePoint(bucket, from, to, partial, totals(values.getOrDefault(bucket.toString(), EMPTY))));
            bucket = daily ? bucket.plusDays(1) : bucket.plusMonths(1);
        }
        return List.copyOf(periods);
    }

    private static Comparator<Building> buildingOrder(ProfitLossFilter filter) {
        Comparator<BigDecimal> order = filter.order() == Order.ASC ? Comparator.naturalOrder() : Comparator.reverseOrder();
        return Comparator.comparing((Building b) -> switch (filter.sort()) {
            case REVENUE -> b.totals().revenue();
            case EXPENSE -> b.totals().expense();
            case PROFIT -> b.totals().profit();
            case PROFIT_MARGIN -> b.totals().profitMargin();
        }, Comparator.nullsLast(order)).thenComparing(Building::id);
    }

    private static Summary first(List<Group> rows) {
        return rows.isEmpty() ? EMPTY : rows.getFirst().summary();
    }

    private static Status status(Summary total, BigDecimal profit) {
        if (total.recognized() == 0) return Status.NO_DATA;
        return switch (profit.signum()) {
            case -1 -> Status.NEGATIVE;
            case 1 -> Status.POSITIVE;
            default -> Status.ZERO;
        };
    }

    private static Totals totals(Summary sum) {
        var profit = sum.revenue().subtract(sum.expense());
        return new Totals(sum.revenue(), sum.expense(), profit,
                sum.revenue().signum() > 0 ? percent(profit, sum.revenue()) : null);
    }

    private static BigDecimal percent(BigDecimal part, BigDecimal total) {
        return part.movePointRight(2).divide(total, 2, RoundingMode.HALF_UP);
    }

    private static Instant start(ProfitLossFilter filter) {
        return filter.fromDate().atStartOfDay(ZONE).toInstant();
    }

    private static Instant end(ProfitLossFilter filter) {
        return filter.toDate().plusDays(1).atStartOfDay(ZONE).toInstant();
    }
}
