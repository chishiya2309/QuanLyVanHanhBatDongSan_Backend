package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.JsonNode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth.MutableClock;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.BankingProvider;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.MockBankingProvider;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles({"isolated-test", "test"})
@SpringBootTest(properties = {
        "uc40.api-tests=true", "app.uc41.mock.enabled=true", "app.uc41.mock.supported-banks=VCB",
        "app.uc41.mock.webhook-key=uc41-test-only",
        "spring.datasource.url=jdbc:h2:mem:${random.uuid};MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password=", "spring.jpa.show-sql=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class AutomaticPaymentApiTest extends FundingSourceApiTest {
    static final String CONFIRM = "{\"confirmed\":true}";
    @MockitoSpyBean MockBankingProvider mockBankingProvider;
    @Autowired MutableClock uc41Clock;

    @AfterEach
    void resetClock() {
        uc41Clock.reset();
    }

    @BeforeEach
    void clearSimulationTablesInH2() throws Exception {
        if (!postgres()) {
            jdbc.update("delete from automatic_payment_events");
            jdbc.update("delete from automatic_payment_windows");
            jdbc.update("delete from automatic_payment_connections");
            jdbc.update("delete from automatic_payment_sessions");
        }
    }

    @Test
    void lifecycleEvaluatesVerifiedTransactionTimeAndNeverWritesFinance() throws Exception {
        var source = create(true);
        var path = path(source);
        mvc.perform(get(path).cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligibility").value("SUPPORTED"))
                .andExpect(jsonPath("$.data.state").value("NOT_CONFIGURED"));
        var setup = start(source);
        var connected = callback(setup, "00123456", true).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mode").value("MOCK"))
                .andExpect(jsonPath("$.data.enabled").value(true)).andReturn();
        var details = data(connected);
        var connection = details.get("connectionId").asText();
        var connectedAt = Instant.parse(details.get("connectedAt").asText());

        uc41Clock.advance(Duration.ofSeconds(1));
        write(post(path + "/pause"), CONFIRM).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));
        var pausedAt = windowTime(connection, "ended_at");
        write(post(path + "/check"), "").andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(false));
        uc41Clock.advance(Duration.ofSeconds(1));
        write(post(path + "/resume"), "").andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(true));
        var resumedAt = windowTime(connection, "started_at");
        assertTrue(resumedAt.isAfter(pausedAt));
        webhook(source, connection, "before", connectedAt, false).andExpect(jsonPath("$.data.decision").value("ELIGIBLE_FOR_RECONCILIATION"));
        webhook(source, connection, "before", pausedAt, false).andExpect(jsonPath("$.data.duplicate").value(true))
                .andExpect(jsonPath("$.data.decision").value("ELIGIBLE_FOR_RECONCILIATION"));
        webhook(source, connection, "paused", pausedAt, false).andExpect(jsonPath("$.data.decision").value("MANUAL_REVIEW"));
        webhook(source, connection, "resumed", resumedAt, false).andExpect(jsonPath("$.data.decision").value("ELIGIBLE_FOR_RECONCILIATION"));
        webhook(source, connection, "unknown", null, false).andExpect(jsonPath("$.data.decision").value("MANUAL_REVIEW"));
        webhook(source, connection, "manual", resumedAt, true).andExpect(jsonPath("$.data.decision").value("ALREADY_HANDLED"));
        for (String table : new String[]{"payments", "bank_transfers", "cash_entries", "invoices"}) {
            assertEquals(0, jdbc.queryForObject("select count(*) from " + table, Integer.class), table);
        }
        write(post(path + "/unlink"), CONFIRM).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("NOT_CONFIGURED"));
        assertEquals(5, jdbc.queryForObject("select count(*) from automatic_payment_events where connection_id=?",
                Integer.class, UUID.fromString(connection)));
    }

    @Test
    void rejectsCancelledOldAndReplayedCallbacksAndPreservesPausedConnectionOnRepair() throws Exception {
        var source = create(true);
        var first = start(source);
        write(post(path(source) + "/sessions/" + first.get("sessionId").asText() + "/cancel"), "")
                .andExpect(status().isOk());
        callback(first, "00123456", true).andExpect(status().isConflict());
        var second = start(source);
        callback(first, "00123456", true).andExpect(status().isConflict());
        var firstConnection = data(callback(second, "00123456", true).andExpect(status().isOk()).andReturn())
                .get("connectionId").asText();
        webhook(source, firstConnection, "same-event", uc41Clock.instant(), false)
                .andExpect(jsonPath("$.data.duplicate").value(false));
        callback(second, "00123456", true).andExpect(status().isConflict());
        write(post(path(source) + "/pause"), CONFIRM).andExpect(status().isOk());
        var failedRepair = start(source);
        callback(failedRepair, "00123457", true).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UC41_ACCOUNT_MISMATCH"));
        mvc.perform(get(path(source)).cookie(cookie)).andExpect(jsonPath("$.data.enabled").value(false));
        var repairedConnection = data(callback(start(source), "00123456", true).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false)).andReturn()).get("connectionId").asText();
        webhook(source, repairedConnection, "same-event", uc41Clock.instant(), false)
                .andExpect(jsonPath("$.data.duplicate").value(true));
        assertEquals(2, jdbc.queryForObject("select count(*) from automatic_payment_connections where source_id=?",
                Integer.class, source));
    }

    @Test
    void verifiesScopeEligibilityConsentPermissionAndVersion() throws Exception {
        var source = create(true);
        var path = path(source);
        var anotherAccount = account("HOST");
        host(anotherAccount);
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).cookie(cookie(anotherAccount))).andExpect(status().isNotFound());
        write(post(path + "/sessions"), "{}").andExpect(status().isBadRequest());
        mvc.perform(get(path(create(false))).cookie(cookie)).andExpect(jsonPath("$.data.eligibility").value("UNSUPPORTED"));

        jdbc.update("update funding_sources set bank_code='MB' where id=?", source);
        mvc.perform(get(path).cookie(cookie)).andExpect(jsonPath("$.data.eligibility").value("UNSUPPORTED"));
        write(post(path + "/sessions"), CONFIRM).andExpect(status().isConflict());
        jdbc.update("update funding_sources set bank_code='VCB' where id=?", source);

        var setup = start(source);
        write(patch(BASE + "/" + source), """
                {"version":0,"bankDetails":{"bankCode":"VCB","accountNumber":"00123457","accountHolder":"Nguyen Van An"}}
                """).andExpect(status().isOk());
        callback(setup, "00123456", true).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FUNDING_VERSION_STALE"));
        setup = start(source);
        jdbc.update("update auth_sessions set revoked_at=? where account_id=?", Timestamp.from(Instant.now()), account);
        callback(setup, "00123456", true).andExpect(status().isUnauthorized());
        cookie = cookie(account);
        callback(setup, "00123456", false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UC41_ACCESS_DENIED"));
    }

    @Test
    void persistsRevocationPendingAndRejectsEventsUntilRetrySucceeds() throws Exception {
        var source = create(true);
        var connection = data(callback(start(source), "00123456", true).andExpect(status().isOk()).andReturn())
                .get("connectionId").asText();
        doReturn(false, true).when(mockBankingProvider).revoke(anyString());
        write(post(path(source) + "/unlink"), CONFIRM).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.state").value("REVOCATION_PENDING"));
        write(post(webhookPath(source, connection)).header("X-UC41-Mock-Key", "uc41-test-only"),
                "{\"eventId\":\"blocked\"}").andExpect(status().isConflict());
        write(post(path(source) + "/unlink"), CONFIRM).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("NOT_CONFIGURED"));
    }

    @Test
    void providerFailureExpiresSessionsAndRejectsInvalidCallbackOrWebhook() throws Exception {
        var source = create(true);
        doThrow(new IllegalStateException("provider unavailable")).doCallRealMethod()
                .when(mockBankingProvider).start(any(BankingProvider.Start.class));
        write(post(path(source) + "/sessions"), CONFIRM).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("UC41_PROVIDER_UNAVAILABLE"));
        var first = start(source);
        write(post(first.get("callbackPath").asText()), "{\"code\":\"wrong\",\"granted\":true}")
                .andExpect(status().isConflict());
        jdbc.update("update automatic_payment_sessions set expires_at=? where id=?",
                Timestamp.from(uc41Clock.instant().minusSeconds(1)), UUID.fromString(first.get("sessionId").asText()));
        callback(first, "00123456", true).andExpect(status().isConflict());
        doReturn(BankingProvider.Check.UNAVAILABLE).when(mockBankingProvider).check(anyString());
        callback(start(source), "00123456", true).andExpect(status().isServiceUnavailable());
        doReturn(BankingProvider.Check.HEALTHY).when(mockBankingProvider).check(anyString());
        var connection = data(callback(start(source), "00123456", true).andExpect(status().isOk()).andReturn())
                .get("connectionId").asText();
        write(post(webhookPath(source, connection)).header("X-UC41-Mock-Key", "wrong"),
                "{\"eventId\":\"invalid\"}").andExpect(status().isUnauthorized());
        doReturn(BankingProvider.Check.UNAVAILABLE).when(mockBankingProvider).check(anyString());
        write(post(path(source) + "/check"), "").andExpect(status().isOk()).andExpect(jsonPath("$.data.state").value("DEGRADED"));
        write(post(path(source) + "/resume"), "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UC41_RESUME_FAILED"));
    }

    @Test
    void delayedCheckCannotRestoreUnlinkedConnection() throws Exception {
        var source = create(true);
        callback(start(source), "00123456", true).andExpect(status().isOk());
        var checking = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(call -> {
            checking.countDown();
            if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("test check was not released");
            return BankingProvider.Check.HEALTHY;
        }).when(mockBankingProvider).check(anyString());

        try (var executor = Executors.newSingleThreadExecutor()) {
            var check = executor.submit(() -> write(post(path(source) + "/check"), "").andReturn().getResponse().getStatus());
            try {
                assertTrue(checking.await(10, TimeUnit.SECONDS));
                write(post(path(source) + "/unlink"), CONFIRM).andExpect(status().isOk());
            } finally {
                release.countDown();
            }
            assertEquals(409, check.get(10, TimeUnit.SECONDS));
        }
        mvc.perform(get(path(source)).cookie(cookie)).andExpect(jsonPath("$.data.state").value("NOT_CONFIGURED"));
    }

    @Test
    void changingBankIdentityRequiresRepairAndInactiveSourceCannotStart() throws Exception {
        var source = create(true);
        callback(start(source), "00123456", true).andExpect(status().isOk());
        write(patch(BASE + "/" + source), """
                {"version":0,"bankDetails":{"bankCode":"VCB","accountNumber":"00123457","accountHolder":"Nguyen Van An"}}
                """).andExpect(status().isOk());
        mvc.perform(get(path(source)).cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("RELINK_REQUIRED"));
        write(post(path(source) + "/resume"), "").andExpect(status().isConflict());
        deactivate(source, impact(source)).andExpect(status().isOk());
        write(post(path(source) + "/sessions"), CONFIRM).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UC41_SOURCE_INACTIVE"));
    }

    JsonNode start(UUID source) throws Exception {
        return data(write(post(path(source) + "/sessions"), CONFIRM).andExpect(status().isCreated()).andReturn());
    }

    org.springframework.test.web.servlet.ResultActions callback(JsonNode setup, String number, boolean granted) throws Exception {
        return write(post(setup.get("callbackPath").asText()), json.writeValueAsString(Map.of(
                "code", setup.get("code").asText(), "bankCode", "VCB", "accountNumber", number, "granted", granted)));
    }

    private org.springframework.test.web.servlet.ResultActions webhook(UUID source, String connection, String event,
                                                                        Instant at, boolean manual) throws Exception {
        var body = json.createObjectNode().put("eventId", event).put("manuallyHandled", manual);
        if (at != null) body.put("occurredAt", at.toString());
        return write(post(webhookPath(source, connection)).header("X-UC41-Mock-Key", "uc41-test-only"),
                json.writeValueAsString(body)).andExpect(status().isOk());
    }

    String path(UUID source) { return BASE + "/" + source + "/automatic-payment"; }

    private String webhookPath(UUID source, String connection) {
        return MockBankingProvider.ROUTE + "/sources/" + source + "/connections/" + connection + "/webhook";
    }

    private Instant windowTime(String connection, String column) {
        return jdbc.queryForObject("select max(" + column + ") from automatic_payment_windows where connection_id=?",
                Timestamp.class, UUID.fromString(connection)).toInstant();
    }
}
