package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpenseBreakdownFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExportReportRequest.Format;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinanceFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest.Filter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest.Type;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialLedgerFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialLedgerFilter.Impact;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfitLossFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerPage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ReportExportLimitException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ExportedReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.FinancialExportService;
import com.nimbusds.jose.jwk.RSAKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Semaphore;

@Service
public class FinancialExportServiceImpl implements FinancialExportService {
    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String PURPOSE = "UC76_SCOPE_CONFIRMATION";
    private static final String CONFIRM_AGAIN = "Vui lòng xem trước và xác nhận lại phạm vi xuất báo cáo.";
    private final AuthorizationService authorization;
    private final FinanceReportReader finance;
    private final ProfitLossReportReader profit;
    private final CashLedgerRepository ledger;
    private final ReportExportWriter writer;
    private final ObjectMapper json;
    private final RSAKey key;
    private final Clock clock;
    private final TransactionTemplate read;
    private final int transactionLimit;
    private final Semaphore slots;

    public FinancialExportServiceImpl(AuthorizationService authorization, FinanceReportReader finance,
                                      ProfitLossReportReader profit, CashLedgerRepository ledger,
                                      ReportExportWriter writer, ObjectMapper json, RSAKey key, Clock clock,
                                      PlatformTransactionManager transactions,
                                      @Value("${reports.finance-export.transactions-max-rows:10000}") int transactionLimit,
                                      @Value("${reports.finance-export.max-concurrent:2}") int maxConcurrent) {
        if (transactionLimit < 1 || maxConcurrent < 1) throw new IllegalArgumentException("Invalid financial export limits");
        this.authorization = authorization;
        this.finance = finance;
        this.profit = profit;
        this.ledger = ledger;
        this.writer = writer;
        this.json = json;
        this.key = key;
        this.clock = clock;
        this.transactionLimit = transactionLimit;
        this.slots = new Semaphore(maxConcurrent);
        this.read = new TransactionTemplate(transactions);
        read.setReadOnly(true);
        read.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }

    @Override
    public Preview preview(SessionIdentity identity, FinancialExportRequest request) {
        UUID host = HostExpirySettingsServiceImpl.hostId(identity, authorization);
        var now = clock.instant();
        var resolved = read.execute(status -> resolve(host, request, today(now)));
        long expiry = now.plusSeconds(900).getEpochSecond();
        try {
            var signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(key.toRSAPrivateKey());
            signer.update(payload(host, request, resolved.scope(), expiry));
            return new Preview(resolved.scope(), resolved.changes(),
                    expiry + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign()));
        } catch (GeneralSecurityException | com.nimbusds.jose.JOSEException failure) {
            throw new IllegalStateException("Cannot sign financial export confirmation", failure);
        }
    }

    @Override
    public Result export(SessionIdentity identity, FinancialExportRequest.Confirmed request) {
        UUID host = HostExpirySettingsServiceImpl.hostId(identity, authorization);
        if (request == null || request.configuration() == null) throw new BadRequestException(CONFIRM_AGAIN);
        if (!slots.tryAcquire()) throw new ReportExportLimitException("Đang có quá nhiều lượt xuất. Vui lòng thử lại.");
        try {
            var config = request.configuration();
            var data = read.execute(status -> {
                var now = clock.instant();
                var resolved = resolve(host, config, today(now));
                verify(host, config, resolved.scope(), request.confirmationToken(), now);
                return capture(host, config, resolved.scope(), now);
            });
            var type = config.type();
            String filename = "Bao_cao_" + switch (type) {
                case CASH_FLOW -> "thu_chi";
                case PROFIT_LOSS -> "loi_lo";
                case EXPENSE_BREAKDOWN -> "co_cau_chi_phi";
                case COMBINED -> "tai_chinh_tong_hop";
            } + "_" + data.snapshot().scope().filter().fromDate() + "_" + data.snapshot().scope().filter().toDate()
                    + "." + config.format().extension;
            return new Result(data.snapshot(), new ExportedReport(config.format(), filename,
                    FinancialExportTables.render(writer, config, host, data)));
        } catch (IOException failure) {
            throw new UncheckedIOException("Không thể tạo báo cáo tài chính.", failure);
        } finally {
            slots.release();
        }
    }

    private Resolved resolve(UUID host, FinancialExportRequest request, LocalDate today) {
        if (request == null || request.type() == null || request.format() == null || request.filter() == null) {
            throw new BadRequestException("Vui lòng chọn loại báo cáo, định dạng và phạm vi.");
        }
        if (request.format() == Format.PDF && request.includeTransactions()) {
            throw new BadRequestException("PDF chỉ hỗ trợ tổng hợp. Vui lòng chọn Excel để xuất giao dịch.");
        }
        var original = request.filter();
        var changes = new ArrayList<String>();
        var type = request.type();
        var cashScope = finance.validate(host, cashFilter(original, original.fromDate(), original.toDate()));
        LocalDate from = original.fromDate();
        LocalDate to = original.toDate();
        var period = original.periodType();
        if (type != Type.CASH_FLOW) {
            if (original.sourceId() != null) changes.add("Báo cáo sẽ sử dụng toàn bộ nguồn tiền.");
            if (!original.transactionCategory().isEmpty()) changes.add("Báo cáo sẽ sử dụng toàn bộ danh mục giao dịch.");
        }
        LocalDate comparisonFrom = null;
        LocalDate comparisonTo = null;
        if (hasExpense(type)) {
            var expense = ProfitLossReportReader.expenseFilter(expenseFilter(original), today);
            from = expense.fromDate();
            to = expense.toDate();
            period = expense.periodType();
            var comparison = ProfitLossReportReader.comparisonPeriod(expense);
            comparisonFrom = comparison.from();
            comparisonTo = comparison.to();
        } else {
            if (period != null) changes.add("Kiểu kỳ đối chiếu không áp dụng cho báo cáo đã chọn.");
            period = null;
            if (type == Type.CASH_FLOW) {
                from = cashScope.fromDate();
                to = cashScope.toDate();
            } else {
                var filter = profit.normalize(host, profitFilter(original), today);
                from = filter.fromDate();
                to = filter.toDate();
            }
        }
        var effective = new Filter(from, to, original.areaId(), original.buildingId(), original.roomId(),
                type == Type.CASH_FLOW ? original.sourceId() : null,
                type == Type.CASH_FLOW ? original.transactionCategory() : List.of(), period);
        return new Resolved(new Scope(effective, comparisonFrom, comparisonTo), List.copyOf(changes));
    }

    private byte[] payload(UUID host, FinancialExportRequest configuration, Scope scope, long expiry) {
        return json.writeValueAsBytes(List.of(PURPOSE, host, configuration, scope, expiry));
    }

    private void verify(UUID host, FinancialExportRequest configuration, Scope scope, String token, Instant now) {
        if (token == null || token.length() > 1024) throw new BadRequestException(CONFIRM_AGAIN);
        try {
            var parts = token.split("[.]", -1);
            if (parts.length != 2) throw new BadRequestException(CONFIRM_AGAIN);
            long expiry = Long.parseLong(parts[0]);
            if (now.getEpochSecond() >= expiry) throw new BadRequestException(CONFIRM_AGAIN);
            var verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(key.toRSAPublicKey());
            verifier.update(payload(host, configuration, scope, expiry));
            if (!verifier.verify(Base64.getUrlDecoder().decode(parts[1]))) throw new BadRequestException(CONFIRM_AGAIN);
        } catch (IllegalArgumentException | java.security.SignatureException failure) {
            throw new BadRequestException(CONFIRM_AGAIN);
        } catch (GeneralSecurityException | com.nimbusds.jose.JOSEException failure) {
            throw new IllegalStateException("Cannot verify financial export confirmation", failure);
        }
    }

    private Data capture(UUID host, FinancialExportRequest config, Scope scope, Instant now) {
        var f = scope.filter();
        var type = config.type();
        boolean hasCash = type == Type.CASH_FLOW || type == Type.COMBINED;
        boolean hasProfit = type == Type.PROFIT_LOSS || type == Type.COMBINED;
        long months = ChronoUnit.MONTHS.between(f.fromDate().withDayOfMonth(1), f.toDate().withDayOfMonth(1)) + 1;
        if (hasCash || hasProfit) writer.checkRows(config.format(), months);
        var current = cashFilter(f, f.fromDate(), f.toDate());
        var cash = hasCash ? finance.report(host, current) : null;
        var pnl = hasProfit ? profit.report(host, profitFilter(f), true) : null;
        var expense = hasExpense(type) ? profit.expenseBreakdown(host, expenseFilter(f)) : null;
        var snapshot = new Snapshot(scope, now, "LATEST_AT_EXPORT", cash, pnl, expense);
        boolean empty = cash != null ? cash.emptyMessage() != null : entries(host, current, null, 0).totalElements() == 0;
        var property = ledger.scope(host, f.areaId(), f.buildingId(), f.roomId());
        var labels = ledger.reportLabels(host, property, f.sourceId());
        return new Data(snapshot, labels, empty,
                config.includeTransactions() ? details(host, type, scope, current) : List.of());
    }

    private List<Transaction> details(UUID host, Type type, Scope scope, FinanceFilter current) {
        boolean cash = type == Type.CASH_FLOW || type == Type.COMBINED;
        boolean revenue = type == Type.PROFIT_LOSS || type == Type.COMBINED;
        boolean expenses = type != Type.CASH_FLOW;
        var previous = scope.comparisonFrom() == null ? null :
                cashFilter(scope.filter(), scope.comparisonFrom(), scope.comparisonTo());
        var queries = new ArrayList<DetailQuery>();
        if (cash) queries.add(new DetailQuery(current, null, "Kỳ báo cáo", null));
        if (revenue) queries.add(new DetailQuery(current, Impact.REVENUE, "Kỳ báo cáo", "UC74: Doanh thu"));
        if (expenses) {
            String label = switch (type) {
                case PROFIT_LOSS -> "UC74";
                case EXPENSE_BREAKDOWN -> "UC75";
                default -> "UC74 / UC75";
            };
            queries.add(new DetailQuery(current, Impact.OPERATING_EXPENSE, "Kỳ báo cáo", label + ": Chi phí"));
            queries.add(new DetailQuery(current, Impact.UNKNOWN, "Kỳ báo cáo", label + ": Chưa xác định"));
        }
        if (previous != null) {
            queries.add(new DetailQuery(previous, Impact.OPERATING_EXPENSE, "Kỳ đối chiếu", "UC75: Chi phí"));
            queries.add(new DetailQuery(previous, Impact.UNKNOWN, "Kỳ đối chiếu", "UC75: Chưa xác định"));
        }
        var sizes = queries.stream().map(query -> entries(host, query.filter(), query.impact(), 0).totalElements()).toList();
        long unique = 0;
        for (int i = 0; i < queries.size(); i++) {
            var query = queries.get(i);
            // Classified impacts are disjoint. When UC73 is included, its current-period query already covers them.
            if (!cash || query.impact() == null || query.filter() == previous) unique += sizes.get(i);
        }
        if (unique > transactionLimit || sizes.stream().anyMatch(size -> size > transactionLimit)) throw tooManyTransactions();
        var rows = new LinkedHashMap<UUID, Transaction>();
        for (int i = 0; i < queries.size(); i++) {
            if (sizes.get(i) == 0) continue;
            var query = queries.get(i);
            for (var entry : entries(host, query.filter(), query.impact(), sizes.get(i).intValue()).items()) {
                var row = rows.computeIfAbsent(entry.id(), id -> new Transaction(entry, query.period(), new ArrayList<>()));
                row.roles().add(query.role() == null ? cashRole(entry) : query.role());
            }
        }
        if (rows.size() > transactionLimit) throw tooManyTransactions();
        return rows.values().stream()
                .sorted(Comparator.comparing((Transaction row) -> row.entry().occurredAt()).reversed()
                        .thenComparing(row -> row.entry().id()))
                .toList();
    }

    private static String cashRole(CashLedgerPage.Entry entry) {
        boolean incoming = "IN".equals(entry.reportDirection());
        if (entry.transferId() != null) return incoming ? "UC73: Điều chuyển vào" : "UC73: Điều chuyển ra";
        return incoming ? "UC73: Tổng thu" : "UC73: Tổng chi";
    }

    private CashLedgerPage entries(UUID host, FinanceFilter f, Impact impact, int size) {
        return ledger.entries(host, f, f.fromDate().atStartOfDay(ZONE).toInstant(),
                f.toDate().plusDays(1).atStartOfDay(ZONE).toInstant(), 0, size, null,
                impact == null ? null : new FinancialLedgerFilter(impact, null, false));
    }

    private ReportExportLimitException tooManyTransactions() {
        return new ReportExportLimitException("Vượt giới hạn " + transactionLimit
                + " giao dịch. Vui lòng thu hẹp phạm vi hoặc bỏ tùy chọn xuất chi tiết.");
    }

    private static boolean hasExpense(Type type) {
        return type == Type.EXPENSE_BREAKDOWN || type == Type.COMBINED;
    }

    private static LocalDate today(Instant time) { return time.atZone(ZONE).toLocalDate(); }

    private static FinanceFilter cashFilter(Filter f, LocalDate from, LocalDate to) {
        return new FinanceFilter(from, to, f.areaId(), f.buildingId(), f.roomId(),
                f.sourceId(), f.transactionCategory(), null, null);
    }

    private static ProfitLossFilter profitFilter(Filter f) {
        return new ProfitLossFilter(f.fromDate(), f.toDate(), f.areaId(), f.buildingId(), f.roomId(),
                null, null, null, null, null);
    }

    private static ExpenseBreakdownFilter expenseFilter(Filter f) {
        return new ExpenseBreakdownFilter(f.fromDate(), f.toDate(), f.areaId(), f.buildingId(), f.roomId(),
                f.periodType(), null, null);
    }

    private record Resolved(Scope scope, List<String> changes) {}
    private record DetailQuery(FinanceFilter filter, Impact impact, String period, String role) {}
    record Transaction(CashLedgerPage.Entry entry, String period, List<String> roles) {}
    record Data(Snapshot snapshot, CashLedgerRepository.ReportLabels labels, boolean empty, List<Transaction> transactions) {}
}
