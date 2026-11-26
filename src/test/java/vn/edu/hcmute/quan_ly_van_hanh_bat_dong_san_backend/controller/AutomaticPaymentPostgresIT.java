package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutomaticPaymentConnection;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.AutomaticPaymentRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.BankingProvider;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AutomaticPaymentPostgresIT extends AutomaticPaymentApiTest {
    private static PostgreSQLContainer postgres;
    @MockitoSpyBean AutomaticPaymentRepository automaticPayments;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String url = System.getenv("UC41_TEST_JDBC_URL");
        if (url != null && !url.isBlank()) {
            if (!url.matches("jdbc:postgresql://(?:127\\.0\\.0\\.1|localhost)(?::[0-9]+)?/uc41_test(?:_[A-Za-z0-9]+)?")) {
                throw new IllegalArgumentException("Use a dedicated local database named uc41_test or uc41_test_<suffix>");
            }
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("UC41_TEST_DB_USER", "uc41_test"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("UC41_TEST_DB_PASSWORD", ""));
        } else {
            postgres = new PostgreSQLContainer("postgres:18-alpine");
            postgres.start();
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", postgres::getUsername);
            registry.add("spring.datasource.password", postgres::getPassword);
        }
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @AfterAll
    static void stop() {
        if (postgres != null) postgres.stop();
    }

    @Test
    void concurrentSetupAndDatabaseConstraintAllowOneOpenSession() throws Exception {
        var source = create(true);
        var ready = new CountDownLatch(2);
        var go = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> request = () -> {
                ready.countDown();
                if (!go.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("start not released");
                return write(post(path(source) + "/sessions"), CONFIRM).andReturn().getResponse().getStatus();
            };
            var first = pool.submit(request);
            var second = pool.submit(request);
            try {
                assertTrue(ready.await(10, TimeUnit.SECONDS));
            } finally {
                go.countDown();
            }
            assertEquals(java.util.Set.of(201, 409),
                    java.util.Set.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)));
        }
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into automatic_payment_sessions
                (id, source_id, host_id, source_version, provider, mode, code_hash, expires_at, state)
                select ?, source_id, host_id, source_version, provider, mode, code_hash, expires_at, 'OPEN'
                from automatic_payment_sessions where source_id=?
                """, UUID.randomUUID(), source));
    }

    @Test
    void rejectsDuplicateProviderAccountAcrossSourcesWithoutLeakingOwner() throws Exception {
        var first = create(true);
        callback(start(first), "00123456", true).andExpect(status().isOk());

        var other = account("HOST");
        host(other);
        cookie = cookie(other);
        var second = create(true);
        callback(start(second), "00123456", true).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UC41_DUPLICATE_LINK"));
        mvc.perform(get(path(first)).cookie(cookie)).andExpect(status().isNotFound());
        assertEquals(1, jdbc.queryForObject("select count(*) from automatic_payment_connections where ended_at is null", Integer.class));
    }

    @Test
    void rollbackAfterProviderSuccessRetainsOriginalConnectionAndCleanupReservation() throws Exception {
        var source = create(true);
        var original = data(callback(start(source), "00123456", true).andExpect(status().isOk()).andReturn())
                .get("connectionId").asText();
        var repair = start(source);
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("fixture"))
                .when(automaticPayments).persist(any(AutomaticPaymentConnection.class));
        org.mockito.Mockito.doReturn(false).when(mockBankingProvider).abandon(any());
        callback(repair, "00123456", true).andExpect(status().isInternalServerError());
        mvc.perform(get(path(source)).cookie(cookie)).andExpect(jsonPath("$.data.connectionId").value(original))
                .andExpect(jsonPath("$.data.sessionState").value("CLEANUP_PENDING"));
        org.mockito.Mockito.doReturn(true).when(mockBankingProvider).abandon(any());
        write(post(path(source) + "/sessions/" + repair.get("sessionId").asText() + "/cancel"), "")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.connectionId").value(original));
    }

    @Test
    void permissionRevokedDuringProviderVerificationPreventsActivation() throws Exception {
        var source = create(true);
        var setup = start(source);
        doAnswer(call -> {
            assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            jdbc.update("update auth_sessions set revoked_at=? where account_id=?",
                    java.sql.Timestamp.from(uc41Clock.instant()), account);
            return BankingProvider.Check.HEALTHY;
        }).when(mockBankingProvider).check(anyString());
        callback(setup, "00123456", true).andExpect(status().isUnauthorized());
        assertEquals(0, jdbc.queryForObject("select count(*) from automatic_payment_connections where source_id=?",
                Integer.class, source));
    }
}
