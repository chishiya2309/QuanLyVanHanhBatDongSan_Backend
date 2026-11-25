package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpenseBreakdownFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialLedgerFilter.Impact;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpenseBreakdownReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpenseBreakdownReport.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.ProfitLossRepository.ExpenseGroup;
import java.util.HashMap;
import java.util.HashSet;
import java.time.temporal.ChronoUnit;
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
import java.util.Map;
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
        return report(host, request, false);
    }

    ProfitLossReport report(UUID host, ProfitLossFilter request, boolean export) {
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
                export ? buildings : slice(buildings, filter.buildingPage(), filter.groupSize()),
                export ? rooms : slice(rooms, filter.roomPage(), filter.groupSize()),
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

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ExpenseBreakdownReport expenseBreakdown(UUID host, ExpenseBreakdownFilter request) {
        var today = LocalDate.now(clock.withZone(ZONE));
        var filter = expenseFilter(request, today);
        var from = filter.fromDate();
        var to = filter.toDate();
        var previous = comparisonPeriod(filter);
        ledger.scope(host, filter.areaId(), filter.buildingId(), filter.roomId());
        var scope = new ProfitLossFilter(from, to, filter.areaId(), filter.buildingId(), filter.roomId(),
                null, null, null, null, null);
        var currentGroups = expenseGroups(host, scope, from, to);
        var previousGroups = expenseGroups(host, scope, previous.from(), previous.to());
        var current = expensePeriod(currentGroups, filter, from, to);
        var prior = expensePeriod(previousGroups, filter, previous.from(), previous.to());
        boolean ratioAvailable = current.totalGrossExpense().signum() > 0
                && currentGroups.values().stream().noneMatch(group -> group.expense().signum() < 0);
        var keys = new HashSet<>(currentGroups.keySet());
        keys.addAll(previousGroups.keySet());
        keys.remove(null);
        var categories = keys.stream().map(key -> {
            var currentGroup = currentGroups.get(key);
            var previousGroup = previousGroups.get(key);
            var active = expenseAmounts(currentGroup);
            var base = expenseAmounts(previousGroup);
            var group = currentGroup == null ? previousGroup : currentGroup;
            var delta = active.netExpense().subtract(base.netExpense());
            return new Category(group.code(), group.code() == null ? "Chi phí chưa phân loại" : group.label(),
                    active, base, ratioAvailable ? expensePercent(active.grossExpense(), current.totalGrossExpense(), 1) : null,
                    delta, expenseGrowth(active.netExpense(), base.netExpense()),
                    expenseChange(active, base, delta, prior.unknown().count() == 0),
                    expenseDrillDown(filter, from, to, Impact.OPERATING_EXPENSE, group.code()),
                    expenseDrillDown(filter, previous.from(), previous.to(), Impact.OPERATING_EXPENSE, group.code()));
        }).sorted(expenseOrder(filter)).toList();
        var warnings = new ArrayList<String>();
        warnings.add("Hệ thống chưa hỗ trợ nhận diện hoàn trả từ nhà cung cấp để tính giảm trừ chi phí.");
        if (current.unknown().count() > 0) {
            warnings.add("Một số giao dịch chưa được xác định đầy đủ bản chất tài chính. Kết quả chi phí hiện tại có thể thay đổi sau khi dữ liệu được rà soát.");
        } else if (!current.hasExpenseData()) {
            warnings.add("Không có giao dịch chi phí vận hành phát sinh trong kỳ phân tích đã chọn.");
        }
        if (prior.unknown().count() > 0) {
            warnings.add("Kỳ đối chiếu có giao dịch chưa xác định bản chất. Chỉ số biến động có thể thay đổi sau khi rà soát.");
        }
        if (current.expenseWithoutPropertyCount() > 0 || prior.expenseWithoutPropertyCount() > 0
                || filter.areaId() != null || filter.buildingId() != null || filter.roomId() != null) {
            warnings.add("Chi phí được lọc theo phạm vi bất động sản ghi trên giao dịch. Giao dịch thiếu thông tin phạm vi có thể chỉ xuất hiện trong báo cáo toàn Host.");
        }
        if (filter.roomId() != null) {
            warnings.add("Báo cáo chỉ bao gồm chi phí được ghi nhận trực tiếp cho phòng, chưa bao gồm chi phí chung của tòa nhà.");
        }
        return new ExpenseBreakdownReport(filter, current, prior,
                current.totalNetExpense().subtract(prior.totalNetExpense()),
                expenseGrowth(current.totalNetExpense(), prior.totalNetExpense()), categories,
                current.unknown().count() == 0 ? expenseHighlight(categories, row -> row.current().netExpense()) : null,
                current.unknown().count() == 0 && prior.unknown().count() == 0
                        ? expenseHighlight(categories, Category::expenseDelta) : null,
                ratioAvailable, current.unknown().count() > 0 || prior.unknown().count() > 0,
                false, List.copyOf(warnings));
    }

    static ExpenseBreakdownFilter expenseFilter(ExpenseBreakdownFilter request, LocalDate today) {
        var from = request.fromDate();
        var to = request.toDate();
        var type = request.periodType();
        if (from == null && to == null) {
            if (type == null) type = ExpenseBreakdownFilter.PeriodType.MONTH;
            if (type == ExpenseBreakdownFilter.PeriodType.CUSTOM) throw invalidExpensePeriod();
            from = expensePeriodStart(today, type);
            to = today;
        }
        if (from == null || to == null || from.getYear() < 1 || from.isAfter(to) || to.isAfter(today)) {
            throw invalidExpensePeriod();
        }
        if (type == null) type = ExpenseBreakdownFilter.PeriodType.CUSTOM;
        if (type != ExpenseBreakdownFilter.PeriodType.CUSTOM) {
            var end = from.plusMonths(expensePeriodMonths(type)).minusDays(1);
            if (!from.equals(expensePeriodStart(from, type))
                    || !to.equals(end.isBefore(today) ? end : today)) {
                throw invalidExpensePeriod();
            }
        }
        return new ExpenseBreakdownFilter(from, to, request.areaId(), request.buildingId(), request.roomId(),
                type, request.sort() == null ? ExpenseBreakdownFilter.Sort.NET_EXPENSE : request.sort(),
                request.order() == null ? Order.DESC : request.order());
    }

    record ExpenseDates(LocalDate from, LocalDate to) {}

    static ExpenseDates comparisonPeriod(ExpenseBreakdownFilter filter) {
        var from = filter.fromDate();
        var to = filter.toDate();
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        var previousEnd = from.minusDays(1);
        var previousStart = from.minusDays(days);
        if (filter.periodType() != ExpenseBreakdownFilter.PeriodType.CUSTOM) {
            int months = expensePeriodMonths(filter.periodType());
            var calendarStart = from.minusMonths(months);
            var alignedEnd = calendarStart.plusDays(days - 1);
            if (to.equals(from.plusMonths(months).minusDays(1))) {
                previousStart = calendarStart;
            } else if (alignedEnd.isBefore(from)) {
                previousStart = calendarStart;
                previousEnd = alignedEnd;
            }
        }
        if (previousStart.getYear() < 1) throw invalidExpensePeriod();
        return new ExpenseDates(previousStart, previousEnd);
    }

    private static LocalDate expensePeriodStart(LocalDate date, ExpenseBreakdownFilter.PeriodType type) {
        int months = expensePeriodMonths(type);
        return LocalDate.of(date.getYear(), ((date.getMonthValue() - 1) / months) * months + 1, 1);
    }

    private static int expensePeriodMonths(ExpenseBreakdownFilter.PeriodType type) {
        return switch (type) {
            case MONTH -> 1;
            case QUARTER -> 3;
            case YEAR -> 12;
            case CUSTOM -> throw invalidExpensePeriod();
        };
    }

    private static BadRequestException invalidExpensePeriod() {
        return new BadRequestException("Khoảng thời gian phân tích chi phí không hợp lệ.");
    }

    private Map<String, ExpenseGroup> expenseGroups(UUID host, ProfitLossFilter scope, LocalDate from, LocalDate to) {
        var groups = new HashMap<String, ExpenseGroup>();
        for (var group : reports.expenseGroups(host, scope, from.atStartOfDay(ZONE).toInstant(),
                to.plusDays(1).atStartOfDay(ZONE).toInstant())) {
            groups.put(group.unknownCount() > 0 ? null
                    : group.code() == null ? CashLedgerRepository.UNASSIGNED : group.code(), group);
        }
        return groups;
    }

    private static Period expensePeriod(Map<String, ExpenseGroup> groups, ExpenseBreakdownFilter filter,
                                        LocalDate from, LocalDate to) {
        var gross = groups.values().stream().map(ExpenseGroup::expense).reduce(BigDecimal.ZERO, BigDecimal::add);
        long count = groups.values().stream().mapToLong(ExpenseGroup::count).sum();
        var withoutProperty = groups.values().stream().map(ExpenseGroup::hostLevelExpense)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long withoutPropertyCount = groups.values().stream().mapToLong(ExpenseGroup::hostLevelCount).sum();
        var unknown = groups.get(null);
        var totals = unknown == null ? new ProfitLossReport.Unknown(0, BigDecimal.ZERO, BigDecimal.ZERO)
                : new ProfitLossReport.Unknown(unknown.unknownCount(), unknown.unknownIn(), unknown.unknownOut());
        return new Period(from, to, gross, BigDecimal.ZERO, gross, count, 0, count > 0, totals,
                withoutProperty, withoutPropertyCount,
                unknown == null ? null : expenseDrillDown(filter, from, to, Impact.UNKNOWN, null));
    }

    private static Amounts expenseAmounts(ExpenseGroup group) {
        var expense = group == null ? BigDecimal.ZERO : group.expense();
        return new Amounts(expense, BigDecimal.ZERO, expense, group == null ? 0 : group.count(), 0);
    }

    private static DrillDown expenseDrillDown(ExpenseBreakdownFilter filter, LocalDate from, LocalDate to,
                                               Impact impact, String code) {
        return new DrillDown("/api/v1/cash-ledger", from, to, filter.areaId(), filter.buildingId(),
                filter.roomId(), impact, code, impact == Impact.OPERATING_EXPENSE && code == null);
    }

    private static BigDecimal expensePercent(BigDecimal amount, BigDecimal base, int scale) {
        return amount.movePointRight(2).divide(base, scale, RoundingMode.HALF_UP);
    }

    private static BigDecimal expenseGrowth(BigDecimal current, BigDecimal previous) {
        return previous.signum() > 0 && current.signum() >= 0
                ? expensePercent(current.subtract(previous), previous, 2) : null;
    }

    private static Change expenseChange(Amounts current, Amounts previous, BigDecimal delta, boolean complete) {
        if (current.expenseCount() == 0 && previous.expenseCount() > 0) return Change.NO_LONGER_INCURRED;
        if (complete && previous.netExpense().signum() == 0 && current.netExpense().signum() > 0) return Change.NEW;
        return switch (delta.signum()) {
            case 1 -> Change.INCREASED;
            case -1 -> Change.DECREASED;
            default -> Change.UNCHANGED;
        };
    }

    private static Category expenseHighlight(List<Category> rows,
                                              java.util.function.Function<Category, BigDecimal> metric) {
        return rows.stream().filter(row -> metric.apply(row).signum() > 0)
                .sorted(Comparator.comparing(metric).reversed().thenComparing(Category::code,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .findFirst().orElse(null);
    }

    private static Comparator<Category> expenseOrder(ExpenseBreakdownFilter filter) {
        java.util.function.Function<Category, BigDecimal> value = switch (filter.sort()) {
            case GROSS_EXPENSE -> row -> row.current().grossExpense();
            case NET_EXPENSE -> row -> row.current().netExpense();
            case RATIO -> Category::ratio;
            case EXPENSE_COUNT -> row -> BigDecimal.valueOf(row.current().expenseCount());
            case EXPENSE_DELTA -> Category::expenseDelta;
            case GROWTH_RATE -> Category::growthRate;
        };
        Comparator<BigDecimal> order = filter.order() == Order.ASC ? Comparator.naturalOrder() : Comparator.reverseOrder();
        return Comparator.comparing(value, Comparator.nullsLast(order))
                .thenComparing(Category::code, Comparator.nullsLast(Comparator.naturalOrder()));
    }

    ProfitLossFilter normalize(UUID host, ProfitLossFilter request, LocalDate today) {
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
