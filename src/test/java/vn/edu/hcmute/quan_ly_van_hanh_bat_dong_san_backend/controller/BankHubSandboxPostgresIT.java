package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth.MutableClock;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.BankHubSandbox;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.BankHubSandboxService;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"uc40.api-tests=true", "app.uc41.bankhub.enabled=true",
        "app.uc41.bankhub.webhook-initial-delay-ms=3600000", "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate", "spring.datasource.driver-class-name=org.postgresql.Driver"})
class BankHubSandboxPostgresIT extends FundingSourceApiTest {
    static PostgreSQLContainer postgres;
    @MockitoBean BankHubSandbox bank;
    @Autowired BankHubSandboxService sandbox;
    @Autowired MutableClock clock;

    @DynamicPropertySource
    static void db(DynamicPropertyRegistry registry) {
        String url = System.getenv("UC41_TEST_JDBC_URL");
        if (url == null || url.isBlank()) {
            postgres = new PostgreSQLContainer("postgres:18-alpine");
            postgres.start();
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", postgres::getUsername);
            registry.add("spring.datasource.password", postgres::getPassword);
        } else {
            if (!url.matches("jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost)(?::[0-9]+)?/uc41_test(?:_[A-Za-z0-9]+)?"))
                throw new IllegalArgumentException("Use a dedicated local UC41 database");
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("UC41_TEST_DB_USER", "uc41_test"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("UC41_TEST_DB_PASSWORD", ""));
        }
    }

    @AfterAll
    static void stop() { if (postgres != null) postgres.stop(); }

    @org.junit.jupiter.api.BeforeEach
    void stubBank() {
        when(bank.acceptsWebhook("webhook-test")).thenReturn(true);
        when(bank.acceptsIpn("Apikey ipn-test")).thenReturn(true);
        when(bank.supports("VCB", "individual")).thenReturn(true);
        when(bank.transactionTime(anyString())).thenAnswer(call -> {
            try { return Instant.parse(call.getArgument(0)); } catch (RuntimeException e) { return null; }
        });
    }

    @org.junit.jupiter.api.AfterEach
    void resetClock() { clock.reset(); }

    @Test
    void hostedLifecycleAndIpnAreScopedDurableAndIsolated() throws Exception {
        var source = create(true);
        var company = company();
        var remote = UUID.randomUUID();
        var linkToken = hosted(company, BankHubSandbox.LINK, null);
        String route = path(source);
        mvc.perform(get(route).cookie(cookie)).andExpect(jsonPath("$.data.eligibility").value("UNKNOWN"));
        mvc.perform(get(route).param("accountType", "enterprise").cookie(cookie)).andExpect(jsonPath("$.data.eligibility").value("UNSUPPORTED"));
        write(post(route + "/sessions"), confirm()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.mode").value("SANDBOX"));
        when(bank.account(remote)).thenReturn(remote(remote, company, true));
        var eventId = UUID.randomUUID();
        webhook(linkToken, remote, eventId, "BANK_ACCOUNT_LINKED", "wrong").andExpect(status().isUnauthorized());
        webhook(linkToken, remote, eventId, "BANK_ACCOUNT_LINKED", "webhook-test").andExpect(status().isOk());
        webhook(linkToken, remote, eventId, "BANK_ACCOUNT_LINKED", "webhook-test").andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("select count(*) from bankhub_sandbox_webhooks where xid=?", Integer.class, eventId));
        sandbox.processWebhooks();
        mvc.perform(get(route).cookie(cookie)).andExpect(jsonPath("$.data.state").value("HEALTHY"));
        var beforePause = clock.instant();
        clock.advance(Duration.ofSeconds(2));
        write(post(route + "/pause"), confirm()).andExpect(status().isOk());
        ipn(remote, "late", beforePause.toString(), "Apikey ipn-test").andExpect(status().isOk());
        ipn(remote, "late", beforePause.toString(), "Apikey ipn-test").andExpect(status().isOk());
        ipn(remote, "paused", clock.instant().toString(), "Apikey ipn-test").andExpect(status().isOk());
        ipn(remote, "bad-time", "2026-10-21 00:00:00", "Apikey ipn-test").andExpect(status().isOk());
        ipn(remote, "wrong", beforePause.toString(), "wrong").andExpect(status().isUnauthorized());
        assertEquals(3, jdbc.queryForObject("select count(*) from bankhub_sandbox_ipn where source_id=?", Integer.class, source));
        assertEquals("ELIGIBLE_FOR_RECONCILIATION", decision(remote, "late"));
        assertEquals("MANUAL_REVIEW", decision(remote, "paused"));
        assertEquals("MANUAL_REVIEW", decision(remote, "bad-time"));
        write(post(route + "/resume"), "").andExpect(status().isOk());
        for (String table : new String[]{"bank_transfers", "payments", "invoices", "cash_entries"}) {
            assertEquals(0, jdbc.queryForObject("select count(*) from " + table, Integer.class));
        }

        var unlinkToken = hosted(company, BankHubSandbox.UNLINK, remote);
        write(post(route + "/unlink"), confirm()).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.purpose").value(BankHubSandbox.UNLINK));
        webhook(unlinkToken, remote, UUID.randomUUID(), "BANK_ACCOUNT_INACTIVATED", "webhook-test").andExpect(status().isOk());
        sandbox.processWebhooks();
        mvc.perform(get(route).cookie(cookie)).andExpect(jsonPath("$.data.state").value("INACTIVATED"));
        when(bank.account(remote)).thenReturn(remote(remote, company, false));
        var restoreToken = hosted(company, BankHubSandbox.REACTIVATE, remote);
        write(post(route + "/sessions"), confirm()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.purpose").value(BankHubSandbox.REACTIVATE));
        when(bank.account(remote)).thenReturn(remote(remote, company, true));
        var emptyHistory = json.createObjectNode();
        emptyHistory.putArray("data");
        emptyHistory.putObject("meta").put("has_more", false);
        when(bank.transactions(eq(company), eq(remote), any(), any(), eq(1))).thenReturn(emptyHistory);
        webhook(restoreToken, remote, UUID.randomUUID(), "BANK_ACCOUNT_REACTIVATED", "webhook-test").andExpect(status().isOk());
        sandbox.processWebhooks();
        mvc.perform(get(route).cookie(cookie)).andExpect(jsonPath("$.data.state").value("HEALTHY"))
                .andExpect(jsonPath("$.data.enabled").value(false));
    }

    @Test
    void rejectsForeignCompanyAndLateCancelledWebhook() throws Exception {
        var source = create(true);
        var company = company();
        var otherAccount = account("HOST");
        UUID other = host(otherAccount);
        var otherCompany = UUID.randomUUID();
        jdbc.update("insert into bankhub_companies(host_id,mode,company_xid) values(?,'SANDBOX',?)", other, otherCompany);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update bankhub_companies set company_xid=? where host_id=?", company, other));
        var distant = UUID.randomUUID();
        when(bank.account(distant)).thenReturn(remote(distant, otherCompany, true));
        var first = hosted(company, BankHubSandbox.LINK, null);
        write(post(path(source) + "/sessions"), confirm()).andExpect(status().isCreated());
        webhook(first, distant, UUID.randomUUID(), "BANK_ACCOUNT_LINKED", "webhook-test").andExpect(status().isOk());
        sandbox.processWebhooks();
        assertEquals(0, jdbc.queryForObject("select count(*) from automatic_payment_connections where source_id=?", Integer.class, source));
        var second = hosted(company, BankHubSandbox.LINK, null);
        JsonNode result = data(write(post(path(source) + "/sessions"), confirm()).andExpect(status().isCreated()).andReturn());
        write(post(path(source) + "/sessions/" + result.path("sessionId").asText() + "/cancel"), "").andExpect(status().isOk());
        when(bank.account(distant)).thenReturn(remote(distant, company, true));
        webhook(second, distant, UUID.randomUUID(), "BANK_ACCOUNT_LINKED", "webhook-test").andExpect(status().isOk());
        sandbox.processWebhooks();
        assertEquals(0, jdbc.queryForObject("select count(*) from automatic_payment_connections where source_id=?", Integer.class, source));
        mvc.perform(get(path(source)).cookie(cookie(otherAccount))).andExpect(status().isNotFound());
    }

    private UUID company() {
        var company = UUID.randomUUID();
        jdbc.update("insert into bankhub_companies(host_id,mode,company_xid) values(?,'SANDBOX',?)", host, company);
        when(bank.companyReady(company)).thenReturn(true);
        return company;
    }

    private UUID hosted(UUID company, String purpose, UUID account) {
        var token = UUID.randomUUID();
        when(bank.create(company, purpose, account)).thenReturn(new BankHubSandbox.Link(token,
                "https://sandbox.example.test/link", clock.instant().plusSeconds(600)));
        return token;
    }

    private BankHubSandbox.Account remote(UUID remote, UUID company, boolean active) {
        return new BankHubSandbox.Account(remote, company, "VCB", "00123456", active, active);
    }

    private org.springframework.test.web.servlet.ResultActions webhook(UUID token, UUID remote, UUID id,
                                                                         String type, String secret) throws Exception {
        return mvc.perform(post(BankHubSandbox.ROUTE + "/webhook").header("X-Secret-Key", secret)
                .contentType("application/json").content(json.writeValueAsString(Map.of(
                        "xid", id, "event", type, "timestamp", clock.instant().getEpochSecond(), "version", "1.0",
                        "metadata", Map.of("link_token_xid", token, "bank_account_xid", remote, "account_type", "individual")))));
    }

    private org.springframework.test.web.servlet.ResultActions ipn(UUID remote, String id, String time, String secret) throws Exception {
        return mvc.perform(post(BankHubSandbox.ROUTE + "/ipn").header("Authorization", secret)
                .contentType("application/json").content(json.writeValueAsString(Map.of(
                        "bank_account_xid", remote, "transaction_id", id, "transaction_date", time,
                        "account_number", "00123456", "transfer_type", "credit", "amount", 100))));
    }

    private String decision(UUID remote, String id) {
        return jdbc.queryForObject("select decision from bankhub_sandbox_ipn where account_xid=? and transaction_id=?",
                String.class, remote, id);
    }

    private static String confirm() { return "{\"confirmed\":true,\"accountType\":\"individual\"}"; }
    private static String path(UUID source) { return BASE + "/" + source + "/automatic-payment"; }
}
