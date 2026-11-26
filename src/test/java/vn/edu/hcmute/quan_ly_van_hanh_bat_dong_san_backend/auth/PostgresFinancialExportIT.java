package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest.Confirmed;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest.Filter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialExportRequest.Type;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExportReportRequest.Format;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostAccountCreator;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.FinanceReportReader;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver"})
@AutoConfigureMockMvc
@Import(AuthTestConfiguration.class)
class PostgresFinancialExportIT {
    private static final String ROUTE = "/api/v1/reports/finance/export";
    private static final String PASSWORD = "uc76-test-password";
    private static final LocalDate FROM = LocalDate.of(2026, 10, 1);
    private static final LocalDate TO = LocalDate.of(2026, 10, 20);
    private static PostgreSQLContainer postgres;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired HostAccountCreator creator;
    @Autowired HostRepository hosts;
    @Autowired PasswordEncoder passwords;
    @Autowired PlatformTransactionManager transactions;
    @MockitoSpyBean FinanceReportReader finance;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String url = System.getenv("UC76_TEST_JDBC_URL");
        if (url == null || url.isBlank()) {
            postgres = new PostgreSQLContainer("postgres:18-alpine");
            postgres.start();
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", postgres::getUsername);
            registry.add("spring.datasource.password", postgres::getPassword);
        } else {
            if (!url.matches("jdbc:postgresql://[^/]+/uc76_test(?:_[A-Za-z0-9]+)?")) {
                throw new IllegalArgumentException("Use a dedicated uc76_test PostgreSQL database.");
            }
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> System.getenv("UC76_TEST_DB_USER"));
            registry.add("spring.datasource.password", () -> System.getenv("UC76_TEST_DB_PASSWORD"));
        }
    }

    @AfterAll
    static void stopContainer() {
        if (postgres != null) postgres.stop();
    }

    @Test
    void exportsOneConsistentSnapshotAcrossReportsAndBothPeriods() throws Exception {
        var owner = host();
        var outsider = host();
        UUID source = source(owner);
        UUID outsideSource = source(outsider);
        UUID actual = expense(owner, source, 120, "2026-10-03T00:00:00Z");
        UUID prior = expense(owner, source, 70, "2026-09-19T00:00:00Z");
        expense(outsider, outsideSource, 999, "2026-10-03T00:00:00Z");

        var forbiddenScope = config(outsideSource);
        mvc.perform(CsrfTestClient.protect(mvc, post(ROUTE + "/preview")).cookie(owner.cookie())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(forbiddenScope)))
                .andExpect(status().isNotFound());
        var config = config(source);
        var preview = mvc.perform(CsrfTestClient.protect(mvc, post(ROUTE + "/preview")).cookie(owner.cookie())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(config)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.changes[0]").exists()).andReturn().getResponse();
        var token = json.readTree(preview.getContentAsByteArray()).path("data").path("confirmationToken").asText();
        var request = json.writeValueAsBytes(new Confirmed(config, token));
        mvc.perform(CsrfTestClient.protect(mvc, post(ROUTE)).cookie(outsider.cookie())
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isNotFound());

        doAnswer(call -> {
            Object totals = call.callRealMethod();
            CompletableFuture.runAsync(() -> expense(owner, source, 500, "2026-10-05T00:00:00Z"))
                    .get(10, TimeUnit.SECONDS);
            return totals;
        }).when(finance).report(eq(owner.id()), any());
        var response = mvc.perform(CsrfTestClient.protect(mvc, post(ROUTE)).cookie(owner.cookie())
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_MIXED))
                .andReturn().getResponse();
        var boundary = MediaType.parseMediaType(response.getContentType()).getParameter("boundary");
        var raw = new String(response.getContentAsByteArray(), StandardCharsets.ISO_8859_1);
        var parts = raw.split(java.util.regex.Pattern.quote("--" + boundary));
        var snapshot = json.readTree(partBody(parts[1]));
        assertEquals(120, snapshot.path("cashFlow").path("totalOut").asInt());
        assertEquals(120, snapshot.path("profitLoss").path("expense").asInt());
        assertEquals(120, snapshot.path("expenseBreakdown").path("current").path("totalNetExpense").asInt());
        assertEquals(70, snapshot.path("expenseBreakdown").path("previous").path("totalNetExpense").asInt());
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(partBody(parts[2])))) {
            var rows = workbook.getSheet("Giao dịch cấu thành");
            assertEquals(2, rows.getLastRowNum());
            assertEquals(Set.of(actual.toString(), prior.toString()), Set.of(
                    rows.getRow(1).getCell(0).getStringCellValue(), rows.getRow(2).getCell(0).getStringCellValue()));
            assertEquals(120, workbook.getSheet("Dòng tiền").getRow(2).getCell(1).getNumericCellValue());
        }
        assertEquals(3L, jdbc.queryForObject("select count(*) from cash_entries where host_id=?", Long.class, owner.id()));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "UC76_PERF_TEST", matches = "true")
    void measuresLocalP95WithTenThousandConfirmedTransactions() throws Exception {
        var owner = host();
        var source = source(owner);
        jdbc.update("""
                INSERT INTO cash_entries (id,host_id,source_id,amount,direction,origin,affects_profit,
                    occurred_at,recorded_at,confirmed_at,category_code)
                SELECT gen_random_uuid(),?,?,10,'OUT','MANUAL',true,
                    timestamptz '2026-10-02 00:00:00+07' + n * interval '1 minute',now(),now(),'OPERATING_EXPENSE'
                FROM generate_series(1,10000) n
                """, owner.id(), source);
        var scope = config(null).filter();
        for (var config : List.of(new FinancialExportRequest(Type.COMBINED, Format.XLSX, false, scope),
                new FinancialExportRequest(Type.COMBINED, Format.PDF, false, scope),
                new FinancialExportRequest(Type.COMBINED, Format.XLSX, true, scope))) {
            var preview = mvc.perform(CsrfTestClient.protect(mvc, post(ROUTE + "/preview")).cookie(owner.cookie())
                            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(config)))
                    .andExpect(status().isOk()).andReturn().getResponse();
            var token = json.readTree(preview.getContentAsByteArray()).path("data").path("confirmationToken").asText();
            var body = json.writeValueAsBytes(new Confirmed(config, token));
            long[] samples = new long[20];
            for (int i = -3; i < samples.length; i++) {
                var request = CsrfTestClient.protect(mvc, post(ROUTE)).cookie(owner.cookie())
                        .contentType(MediaType.APPLICATION_JSON).content(body);
                long start = System.nanoTime();
                mvc.perform(request).andExpect(status().isOk());
                if (i >= 0) samples[i] = System.nanoTime() - start;
            }
            java.util.Arrays.sort(samples);
            System.out.printf("UC76 local p95 %s details=%s: %.1f ms (20 runs; 10,000 transactions)%n",
                    config.format(), config.includeTransactions(), samples[18] / 1_000_000.0);
        }
    }

    private static byte[] partBody(String part) {
        return part.substring(part.indexOf("\r\n\r\n") + 4, part.length() - 2)
                .getBytes(StandardCharsets.ISO_8859_1);
    }

    private static FinancialExportRequest config(UUID source) {
        return new FinancialExportRequest(Type.COMBINED, Format.XLSX, true,
                new Filter(FROM, TO, null, null, null, source, List.of(), null));
    }

    private Owner host() throws Exception {
        String mobile = "+8490" + java.util.concurrent.ThreadLocalRandom.current().nextInt(1000000, 9999999);
        String login = UUID.randomUUID() + "@example.test";
        var account = new TransactionTemplate(transactions).execute(tx ->
                creator.create(login, "Host UC76", mobile, passwords.encode(PASSWORD)));
        var result = mvc.perform(CsrfTestClient.protect(mvc, post("/api/v1/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("loginName", login, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        return new Owner(hosts.findByAccountId(account.getId()).orElseThrow().getId(),
                AuthApiTest.cookie(result, "crm_access"));
    }

    private UUID source(Owner owner) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into funding_sources(id,host_id,name,name_key,type) values(?,?,?,?,'CASH')",
                id, owner.id(), id.toString(), id.toString());
        return id;
    }

    private UUID expense(Owner owner, UUID source, long amount, String time) {
        UUID id = UUID.randomUUID();
        var recorded = Timestamp.from(Instant.parse(time));
        jdbc.update("""
                INSERT INTO cash_entries (id,host_id,source_id,amount,direction,origin,affects_profit,
                    occurred_at,recorded_at,confirmed_at,category_code)
                VALUES (?,?,?,?,'OUT','MANUAL',true,?,?,?,'OPERATING_EXPENSE')
                """, id, owner.id(), source, amount, recorded, recorded, recorded);
        return id;
    }

    private record Owner(UUID id, Cookie cookie) {}
}
