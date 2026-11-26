package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.json.JsonMapper;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.FinancialExportController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpenseBreakdownFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExportReportRequest.Format;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinanceFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest.Confirmed;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest.Filter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest.Type;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialLedgerFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialLedgerFilter.Impact;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfitLossFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerPage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpenseBreakdownReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FinanceReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProfitLossReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ReportExportLimitException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.Principal;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ScopedQuery;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ExportedReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.FinancialExportService;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FinancialExportTest {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal AMOUNT = BigDecimal.valueOf(123456);
    private static final Instant NOW = Instant.parse("2026-11-25T02:00:00Z");
    private static final LocalDate FROM = LocalDate.of(2026, 11, 1);
    private static final LocalDate TO = LocalDate.of(2026, 11, 24);
    private static final UUID HOST = UUID.randomUUID();
    private static final UUID SOURCE = UUID.randomUUID();
    private static final UUID CURRENT = UUID.randomUUID();
    private static final UUID PREVIOUS = UUID.randomUUID();
    private final FinanceReportReader finance = mock(FinanceReportReader.class);
    private final ProfitLossReportReader profit = mock(ProfitLossReportReader.class);
    private final CashLedgerRepository ledger = mock(CashLedgerRepository.class);
    private final JsonMapper json = JsonMapper.builder().build();
    private final SessionIdentity host = identity(HOST);
    private FinancialExportService service;

    @BeforeEach
    void setup() throws Exception {
        var authorization = mock(AuthorizationService.class);
        when(authorization.scopedQuery(any())).thenAnswer(invocation ->
                new ScopedQuery(((Principal) invocation.getArgument(0)).hostId(), null, null, 0, 20));
        var transaction = mock(PlatformTransactionManager.class);
        when(transaction.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
        service = new FinancialExportServiceImpl(authorization, finance, profit, ledger,
                new ReportExportWriter(10000, 2000, 100, 20_000_000), json, new RSAKeyGenerator(2048).generate(),
                Clock.fixed(NOW, ZoneOffset.UTC), transaction, 2, 2);
        when(ledger.reportLabels(eq(HOST), nullable(CashLedgerRepository.Scope.class), nullable(UUID.class)))
                .thenReturn(new CashLedgerRepository.ReportLabels("Cửa hàng kiểm thử", null, null, null, null));
        when(finance.validate(any(), any())).thenAnswer(invocation -> invocation.getArgument(1));
        when(profit.normalize(any(), any(), any())).thenAnswer(invocation -> invocation.getArgument(1));
        when(finance.report(eq(HOST), any())).thenAnswer(invocation -> {
            FinanceFilter f = invocation.getArgument(1);
            return new FinanceReport(ZERO, AMOUNT, AMOUNT.negate(), ZERO, ZERO, "DAY", f,
                    List.of(new FinanceReport.TimePoint(FROM, ZERO, AMOUNT, AMOUNT.negate(), ZERO, ZERO, f)),
                    List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null);
        });
        when(profit.report(eq(HOST), any(), eq(true))).thenAnswer(invocation -> {
            ProfitLossFilter f = invocation.getArgument(1);
            var totals = new ProfitLossReport.Totals(ZERO, AMOUNT, AMOUNT.negate(), null);
            return new ProfitLossReport(f, "DAY", ZERO, ZERO, AMOUNT, ZERO, ZERO, AMOUNT, AMOUNT.negate(), null,
                    ProfitLossReport.Status.NEGATIVE, null, List.of(new ProfitLossReport.TimePoint(FROM, FROM, TO, false, totals)),
                    List.of(), List.of(), List.of(), new ProfitLossReport.PageWindow(0, 100, 0),
                    new ProfitLossReport.PageWindow(0, 100, 0), new ProfitLossReport.Totals(ZERO, ZERO, ZERO, null),
                    new ProfitLossReport.Unknown(0, ZERO, ZERO), "Cơ sở thực thu, thực chi", false, List.of(), List.of(), null);
        });
        when(profit.expenseBreakdown(eq(HOST), any())).thenAnswer(invocation -> {
            ExpenseBreakdownFilter f = invocation.getArgument(1);
            var prior = ProfitLossReportReader.comparisonPeriod(f);
            var amounts = new ExpenseBreakdownReport.Amounts(AMOUNT, ZERO, AMOUNT, 1, 0);
            var category = new ExpenseBreakdownReport.Category("REPAIR", "Sửa chữa", amounts, amounts,
                    BigDecimal.valueOf(100), ZERO, ZERO, ExpenseBreakdownReport.Change.UNCHANGED, null, null);
            return new ExpenseBreakdownReport(f, period(FROM, TO), period(prior.from(), prior.to()), ZERO, ZERO,
                    List.of(category), category, null, true, false, false, List.of());
        });
        when(ledger.entries(eq(HOST), any(), any(), any(), eq(0), anyInt(), isNull(), nullable(FinancialLedgerFilter.class)))
                .thenAnswer(invocation -> {
                    FinanceFilter filter = invocation.getArgument(1);
                    FinancialLedgerFilter financial = invocation.getArgument(7);
                    int size = invocation.getArgument(5);
                    boolean current = filter.fromDate().equals(FROM);
                    boolean match = financial == null && current
                            || financial != null && financial.financialImpact() == Impact.OPERATING_EXPENSE;
                    return new CashLedgerPage(match && size > 0 ? List.of(entry(current ? CURRENT : PREVIOUS, filter.fromDate()))
                            : List.of(), 0, size, match ? 1 : 0);
                });
    }

    @Test
    void generatesEveryReportInBothFormatsAndOnlyRelevantSections() throws Exception {
        for (var type : Type.values()) {
            for (var format : Format.values()) {
                var result = export(configuration(type, format, false, null));
                assertTrue(result.file().filename().endsWith("." + format.extension));
                var snapshot = result.snapshot();
                boolean cash = type == Type.CASH_FLOW || type == Type.COMBINED;
                boolean pnl = type == Type.PROFIT_LOSS || type == Type.COMBINED;
                boolean expense = type == Type.EXPENSE_BREAKDOWN || type == Type.COMBINED;
                assertEquals(cash, snapshot.cashFlow() != null);
                assertEquals(pnl, snapshot.profitLoss() != null);
                assertEquals(expense, snapshot.expenseBreakdown() != null);
                if (format == Format.XLSX) {
                    try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(result.file().bytes()))) {
                        assertEquals(cash, workbook.getSheet("Dòng tiền") != null);
                        assertEquals(pnl, workbook.getSheet("Lời lỗ") != null);
                        assertEquals(expense, workbook.getSheet("Cơ cấu chi phí") != null);
                        assertNull(workbook.getSheet("Giao dịch cấu thành"));
                    }
                } else {
                    try (var pdf = Loader.loadPDF(result.file().bytes())) {
                        var content = new PDFTextStripper().getText(pdf);
                        assertTrue(content.contains("Trang 1"));
                        assertTrue(content.contains("123456"));
                        assertEquals(cash, content.contains("Dòng tiền ròng (VNĐ)"));
                        assertEquals(pnl, content.contains("Lợi nhuận quản trị (VNĐ)"));
                        assertEquals(expense, content.contains("Chi phí ròng (VNĐ)"));
                    }
                }
            }
        }
    }

    @Test
    void combinedTransactionsHaveOneRowPerIdAcrossBothPeriodsAndSafeTypedCells() throws Exception {
        var result = export(configuration(Type.COMBINED, Format.XLSX, true, SOURCE));
        assertEquals(result.snapshot().profitLoss().expense(), result.snapshot().expenseBreakdown().current().totalNetExpense());
        assertNull(result.snapshot().scope().filter().sourceId());
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(result.file().bytes()))) {
            var sheet = workbook.getSheet("Giao dịch cấu thành");
            assertEquals(2, sheet.getLastRowNum());
            var current = sheet.getRow(1);
            var previous = sheet.getRow(2);
            assertEquals(CURRENT.toString(), current.getCell(0).getStringCellValue());
            assertEquals(PREVIOUS.toString(), previous.getCell(0).getStringCellValue());
            assertEquals("Kỳ đối chiếu", previous.getCell(2).getStringCellValue());
            assertEquals(CellType.NUMERIC, current.getCell(1).getCellType());
            assertEquals(AMOUNT.doubleValue(), current.getCell(6).getNumericCellValue());
            assertEquals(CellType.STRING, current.getCell(11).getCellType());
            assertEquals("=1+1", current.getCell(11).getStringCellValue());
            assertTrue(current.getCell(12).getStringCellValue().contains("UC74 / UC75"));
            assertTrue(sheet.getPaneInformation().isFreezePane());
            assertTrue(sheet.getCTWorksheet().isSetAutoFilter());
        }
    }

    @Test
    void scopeConfirmationBindsHostConfigurationAndEffectiveFilters() {
        var config = configuration(Type.COMBINED, Format.XLSX, true, SOURCE);
        var preview = service.preview(host, config);
        assertEquals(1, preview.changes().size());
        assertNull(preview.scope().filter().sourceId());
        assertThrows(BadRequestException.class, () -> service.export(host, new Confirmed(config, null)));
        assertThrows(BadRequestException.class, () -> service.export(identity(UUID.randomUUID()), new Confirmed(config, preview.confirmationToken())));
        assertThrows(BadRequestException.class, () -> service.export(host,
                new Confirmed(configuration(Type.COMBINED, Format.XLSX, false, SOURCE), preview.confirmationToken())));
        assertThrows(BadRequestException.class, () -> service.preview(host, configuration(Type.COMBINED, Format.PDF, true, null)));
        verifyNoInteractions(ledger);
    }

    @Test
    void rejectsTooManyTransactionsBeforeFetchingRows() {
        when(ledger.entries(eq(HOST), any(), any(), any(), eq(0), eq(0), isNull(), isNull()))
                .thenReturn(new CashLedgerPage(List.of(), 0, 0, 3));
        assertThrows(ReportExportLimitException.class, () -> export(configuration(Type.CASH_FLOW, Format.XLSX, true, null)));
        verify(ledger, never()).entries(eq(HOST), any(), any(), any(), eq(0), intThat(size -> size > 0), isNull(), any());
    }

    @Test
    void createsAFileForAnEmptyCurrentPeriod() throws Exception {
        when(finance.report(eq(HOST), any())).thenAnswer(invocation -> new FinanceReport(ZERO, ZERO, ZERO, ZERO, ZERO,
                "DAY", invocation.getArgument(1), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), "Không có dòng tiền."));
        when(ledger.entries(eq(HOST), any(), any(), any(), eq(0), eq(0), isNull(), isNull()))
                .thenReturn(new CashLedgerPage(List.of(), 0, 0, 0));
        var result = export(configuration(Type.CASH_FLOW, Format.XLSX, true, null));
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(result.file().bytes()))) {
            assertEquals(0, workbook.getSheet("Dòng tiền").getRow(1).getCell(1).getNumericCellValue());
            assertNotNull(workbook.getSheet("Giao dịch cấu thành"));
            assertTrue(workbook.getSheet("Ghi chú").getRow(3).getCell(1).getStringCellValue().contains("Không có giao dịch"));
        }
    }

    @Test
    void propagatesFailureInOneCombinedSourceBeforeRendering() {
        when(profit.expenseBreakdown(eq(HOST), any())).thenThrow(new IllegalStateException("query failed"));
        assertThrows(IllegalStateException.class, () -> export(configuration(Type.COMBINED, Format.XLSX, true, null)));
        verifyNoInteractions(ledger);
    }

    @Test
    void writesMultipartSnapshotAndFileThroughMvc() throws Exception {
        var mocked = mock(FinancialExportService.class);
        var config = configuration(Type.CASH_FLOW, Format.PDF, false, null);
        var result = new FinancialExportService.Result(new FinancialExportService.Snapshot(
                new FinancialExportService.Scope(config.filter(), null, null), NOW, "LATEST_AT_EXPORT", null, null, null),
                new ExportedReport(Format.PDF, "Bao_cao.pdf", "%PDF-fixture".getBytes(StandardCharsets.UTF_8)));
        when(mocked.export(any(), any())).thenReturn(result);
        var mvc = MockMvcBuilders.standaloneSetup(new FinancialExportController(mocked, json)).build();
        var response = mvc.perform(post("/api/v1/reports/finance/export").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(new Confirmed(config, "token"))))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_MIXED))
                .andReturn().getResponse();
        var body = response.getContentAsString(StandardCharsets.UTF_8);
        assertTrue(body.contains("LATEST_AT_EXPORT"));
        assertTrue(body.contains("Bao_cao.pdf"));
        assertTrue(body.contains("%PDF-fixture"));
        assertTrue(response.getContentType().contains("boundary="));
    }

    private FinancialExportService.Result export(FinancialExportRequest config) {
        var preview = service.preview(host, config);
        return service.export(host, new Confirmed(config, preview.confirmationToken()));
    }

    private static FinancialExportRequest configuration(Type type, Format format, boolean details, UUID source) {
        return new FinancialExportRequest(type, format, details, new Filter(FROM, TO, null, null, null, source, List.of(), null));
    }

    private static ExpenseBreakdownReport.Period period(LocalDate from, LocalDate to) {
        return new ExpenseBreakdownReport.Period(from, to, AMOUNT, ZERO, AMOUNT, 1, 0, true,
                new ProfitLossReport.Unknown(0, ZERO, ZERO), ZERO, 0, null);
    }

    private static CashLedgerPage.Entry entry(UUID id, LocalDate date) {
        return new CashLedgerPage.Entry(id, SOURCE, AMOUNT.longValue(), "OUT", "MANUAL", "REPAIR",
                date.atStartOfDay(ZoneOffset.UTC).toInstant(), NOW, NOW, HOST, "CASH",
                null, null, null, null, null, null, null, null, null, "=1+1", List.of(), "OUT", AMOUNT.longValue(), "HOST_CONFIRMED");
    }

    private static SessionIdentity identity(UUID hostId) {
        return new SessionIdentity(UUID.randomUUID(), new Principal(UUID.randomUUID(), AccountRole.HOST, hostId, null), "host");
    }
}
