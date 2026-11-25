package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialLedgerFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinanceFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerPage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FinanceReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository.Aggregate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FinanceReportReader {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String EMPTY = "Chưa có giao dịch thu chi được ghi nhận trong khoảng thời gian đã chọn.";
    private static final Map<String, String> COMPOSITION = Map.of(
            "RENTAL_IN", "Thu từ hoạt động cho thuê", "OPERATING_OUT", "Chi cho hoạt động vận hành",
            "DEPOSIT", "Dòng tiền đặt cọc", "OTHER", "Dòng tiền khác", "TRANSFER", "Điều chuyển nội bộ",
            "UNCLASSIFIED", "Chưa phân loại");

    private final CashLedgerRepository ledger;
    private final FundingSourceRepository sources;
    private final Clock clock;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public FinanceReport report(UUID host, FinanceFilter request) {
        if (request.dimension() != null || request.groupKey() != null) {
            throw new BadRequestException("Bộ lọc nhóm chỉ áp dụng cho sổ thu chi.");
        }
        var filter = validate(host, request);
        boolean daily = ChronoUnit.DAYS.between(filter.fromDate(), filter.toDate()) < 31;
        var rows = ledger.aggregate(host, filter, start(filter), end(filter), daily).stream()
                .collect(Collectors.groupingBy(Aggregate::dimension));
        var total = rows.getOrDefault("total", List.of(zero())).getFirst();
        boolean empty = rows.isEmpty();
        return new FinanceReport(total.in(), total.out(), total.in().subtract(total.out()),
                total.transferIn(), total.transferOut(), daily ? "DAY" : "MONTH", filter,
                daily && !empty ? series(rows, filter, true) : List.of(),
                empty ? List.of() : series(rows, filter, false),
                groups(rows, filter, "area"), groups(rows, filter, "building"), groups(rows, filter, "room"),
                groups(rows, filter, "category"), groups(rows, filter, "source"),
                groups(rows, filter, "composition"), empty ? EMPTY : null);
    }

    static FundingFailure unavailable(RuntimeException failure) {
        var error = new FundingFailure(HttpStatus.INTERNAL_SERVER_ERROR, "FINANCE_REPORT_UNAVAILABLE",
                "Không thể tải báo cáo thu chi và dòng tiền lúc này. Vui lòng thử lại sau.");
        error.initCause(failure);
        return error;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CashLedgerPage entries(UUID host, FinanceFilter request, int page, int size, UUID entryId) {
        return entries(host, request, page, size, entryId, null);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CashLedgerPage entries(UUID host, FinanceFilter request, int page, int size, UUID entryId,
                                  FinancialLedgerFilter financial) {
        if (financial != null) {
            financial.validate();
            if (request.fromDate() == null || request.toDate() == null
                    || request.toDate().isAfter(LocalDate.now(clock.withZone(ZONE)))) {
                throw new BadRequestException("Truy vết tài chính yêu cầu khoảng ngày hợp lệ.");
            }
            if (financial.financialCategoryCode() != null) {
                if (CashLedgerRepository.UNASSIGNED.equals(financial.financialCategoryCode())) {
                    throw new BadRequestException("Dùng uncategorized để lọc nhóm chưa phân loại.");
                }
                ledger.validateCategories(List.of(financial.financialCategoryCode()));
            }
        }
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new BadRequestException("Phân trang không hợp lệ.");
        }
        var filter = validate(host, request);
        return financial == null
                ? ledger.entries(host, filter, start(filter), end(filter), page, size, entryId)
                : ledger.entries(host, filter, start(filter), end(filter), page, size, entryId, financial);
    }

    private FinanceFilter validate(UUID host, FinanceFilter filter) {
        LocalDate from = filter.fromDate();
        LocalDate to = filter.toDate();
        if (from == null && to == null) {
            YearMonth month = YearMonth.from(LocalDate.now(clock.withZone(ZONE)));
            from = month.minusMonths(11).atDay(1);
            to = month.atEndOfMonth();
        }
        if (from == null || to == null || from.isAfter(to) || from.getYear() < 1 || to.getYear() > 9999) {
            throw new BadRequestException("Khoảng thời gian báo cáo không hợp lệ.");
        }
        ledger.scope(host, filter.areaId(), filter.buildingId(), filter.roomId());
        if (filter.sourceId() != null && sources.findByIdAndHostId(filter.sourceId(), host).isEmpty()) {
            throw new ResourceNotFoundException("Nguồn tiền không tồn tại trong phạm vi quản lý.");
        }
        ledger.validateCategories(filter.transactionCategory());
        if ((filter.dimension() == null) != (filter.groupKey() == null)
                || (filter.dimension() != null && !CashLedgerRepository.DIMENSIONS.containsKey(filter.dimension()))) {
            throw new BadRequestException("Nhóm giao dịch không hợp lệ.");
        }
        validateGroup(host, filter.dimension(), filter.groupKey());
        return filter.drillDown(from, to, filter.dimension(), filter.groupKey());
    }

    private void validateGroup(UUID host, String dimension, String key) {
        if (dimension == null) return;
        if ("composition".equals(dimension)) {
            if (!COMPOSITION.containsKey(key)) throw new BadRequestException("Nhóm dòng tiền không hợp lệ.");
            return;
        }
        if ("category".equals(dimension)) {
            ledger.validateCategories(List.of(key));
            return;
        }
        if (CashLedgerRepository.UNASSIGNED.equals(key) && !"source".equals(dimension)) return;
        UUID id;
        try {
            id = UUID.fromString(key);
            if (!id.toString().equals(key)) throw new IllegalArgumentException();
        } catch (IllegalArgumentException error) {
            throw new BadRequestException("Mã nhóm giao dịch không hợp lệ.");
        }
        if ("source".equals(dimension)) {
            if (sources.findByIdAndHostId(id, host).isEmpty()) {
                throw new ResourceNotFoundException("Nguồn tiền không tồn tại trong phạm vi quản lý.");
            }
        } else {
            ledger.scope(host, "area".equals(dimension) ? id : null,
                    "building".equals(dimension) ? id : null, "room".equals(dimension) ? id : null);
        }
    }

    private static List<FinanceReport.Group> groups(Map<String, List<Aggregate>> rows, FinanceFilter filter, String dimension) {
        return rows.getOrDefault(dimension, List.of()).stream().map(row -> {
            String label = switch (dimension) {
                case "composition" -> COMPOSITION.get(row.key());
                case "category" -> row.label() == null ? "Chưa phân loại" : row.label();
                default -> row.label() == null ? "Chưa phân bổ" : row.label();
            };
            return new FinanceReport.Group(row.key(), label, row.in(), row.out(), row.in().subtract(row.out()),
                    row.transferIn(), row.transferOut(),
                    filter.drillDown(filter.fromDate(), filter.toDate(), dimension, row.key()));
        }).toList();
    }

    private static List<FinanceReport.TimePoint> series(Map<String, List<Aggregate>> rows, FinanceFilter filter, boolean daily) {
        var values = rows.getOrDefault(daily ? "day" : "month", List.of()).stream()
                .collect(Collectors.toMap(Aggregate::key, Function.identity()));
        var result = new ArrayList<FinanceReport.TimePoint>();
        LocalDate bucket = daily ? filter.fromDate() : filter.fromDate().withDayOfMonth(1);
        while (!bucket.isAfter(filter.toDate())) {
            LocalDate last = daily ? bucket : YearMonth.from(bucket).atEndOfMonth();
            var row = values.getOrDefault(bucket.toString(), zero());
            var drillDown = filter.drillDown(bucket.isBefore(filter.fromDate()) ? filter.fromDate() : bucket,
                    last.isAfter(filter.toDate()) ? filter.toDate() : last, filter.dimension(), filter.groupKey());
            result.add(new FinanceReport.TimePoint(bucket, row.in(), row.out(), row.in().subtract(row.out()),
                    row.transferIn(), row.transferOut(), drillDown));
            bucket = daily ? bucket.plusDays(1) : bucket.plusMonths(1);
        }
        return result;
    }

    private static Instant start(FinanceFilter filter) { return filter.fromDate().atStartOfDay(ZONE).toInstant(); }
    private static Instant end(FinanceFilter filter) { return filter.toDate().plusDays(1).atStartOfDay(ZONE).toInstant(); }
    private static Aggregate zero() {
        return new Aggregate("", "", "", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }
}

