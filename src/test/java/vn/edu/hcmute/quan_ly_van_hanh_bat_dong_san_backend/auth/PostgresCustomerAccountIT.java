package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerRoutes.BASE;

@org.junit.jupiter.api.condition.EnabledIf("isDockerAvailable")
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "uc08.postgres-tests=true"
})
class PostgresCustomerAccountIT extends CustomerAccountApiTest {

    static boolean isDockerAvailable() {
        String external = System.getenv("UC02_TEST_JDBC_URL");
        if (external != null && !external.isBlank()) {
            return true;
        }
        try {
            return org.testcontainers.DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable t) {
            return false;
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresAuthIT.database(registry);
    }

    @AfterAll
    static void stopContainer() {
        PostgresAuthIT.stopContainer();
    }

    @BeforeEach
    @AfterEach
    void clearFaults() {
        for (var table : List.of("accounts", "customers")) {
            jdbc.execute("DROP TRIGGER IF EXISTS uc08_test_failure ON " + table);
        }
        jdbc.execute("DROP FUNCTION IF EXISTS uc08_test_failure()");
    }

    @Test
    void concurrentDuplicateEmailForDifferentCustomersHaveOneWinner() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customerA = createCustomer(cookie, "Customer A");
        UUID customerB = createCustomer(cookie, "Customer B");

        var bodyA = Map.of(
                "email", "race_email@customer.test",
                "password", "CustomerPassword123@",
                "confirmPassword", "CustomerPassword123@",
                "customerVersion", 0
        );
        var bodyB = Map.of(
                "email", "race_email@customer.test",
                "password", "AnotherPassword123@",
                "confirmPassword", "AnotherPassword123@",
                "customerVersion", 0
        );

        Callable<Integer> callA = () -> write(post(BASE + "/" + customerA + "/account"), cookie, bodyA).andReturn().getResponse().getStatus();
        Callable<Integer> callB = () -> write(post(BASE + "/" + customerB + "/account"), cookie, bodyB).andReturn().getResponse().getStatus();

        List<Integer> statuses = race(callA, callB);
        assertEquals(List.of(201, 409), statuses);
        assertEquals(1, jdbc.queryForObject("select count(*) from accounts where login_name_norm='race_email@customer.test'", Integer.class));
    }

    @Test
    void concurrentProvisionForSameCustomerHaveOneWinner() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customer = createCustomer(cookie, "Customer Solo");

        var bodyA = Map.of(
                "email", "email1@customer.test",
                "password", "CustomerPassword123@",
                "confirmPassword", "CustomerPassword123@",
                "customerVersion", 0
        );
        var bodyB = Map.of(
                "email", "email2@customer.test",
                "password", "CustomerPassword123@",
                "confirmPassword", "CustomerPassword123@",
                "customerVersion", 0
        );

        Callable<Integer> callA = () -> write(post(BASE + "/" + customer + "/account"), cookie, bodyA).andReturn().getResponse().getStatus();
        Callable<Integer> callB = () -> write(post(BASE + "/" + customer + "/account"), cookie, bodyB).andReturn().getResponse().getStatus();

        List<Integer> statuses = race(callA, callB);
        assertEquals(List.of(201, 409), statuses);
        assertEquals(1, jdbc.queryForObject("select count(*) from accounts where role='CUSTOMER'", Integer.class));
    }

    @Test
    void concurrentLockAndLoginEnsuresNoActiveSession() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customerId = createCustomer(cookie, "Customer Race");

        write(post(BASE + "/" + customerId + "/account"), cookie, Map.of(
                "email", "race_tenant@customer.test",
                "password", "TenantPassword123@",
                "confirmPassword", "TenantPassword123@",
                "customerVersion", 0
        ));

        Callable<Integer> lockCall = () -> write(patch(BASE + "/" + customerId + "/account/lock"), cookie, Map.of()).andReturn().getResponse().getStatus();
        Callable<Integer> loginCall = () -> write(post("/api/v1/auth/login"), null, Map.of(
                "loginName", "race_tenant@customer.test", "password", "TenantPassword123@"
        )).andReturn().getResponse().getStatus();

        race(lockCall, loginCall);

        // Account must be LOCKED
        String status = jdbc.queryForObject("select status from accounts where login_name_norm='race_tenant@customer.test'", String.class);
        assertEquals("LOCKED", status);

        // No active sessions should remain for this account
        UUID accountId = jdbc.queryForObject("select id from accounts where login_name_norm='race_tenant@customer.test'", UUID.class);
        Integer activeSessions = jdbc.queryForObject("select count(*) from auth_sessions where account_id=? and revoked_at is null", Integer.class, accountId);
        assertEquals(0, activeSessions);
    }

    @Test
    void concurrentLockAndUnlockRunsSafelyWithoutDeadlock() throws Exception {
        Cookie cookie = login(host("owner"));
        UUID customerId = createCustomer(cookie, "Customer Conflict");

        write(post(BASE + "/" + customerId + "/account"), cookie, Map.of(
                "email", "conflict@customer.test",
                "password", "Password123@",
                "confirmPassword", "Password123@",
                "customerVersion", 0
        ));

        Callable<Integer> lockCall = () -> write(patch(BASE + "/" + customerId + "/account/lock"), cookie, Map.of()).andReturn().getResponse().getStatus();
        Callable<Integer> unlockCall = () -> write(patch(BASE + "/" + customerId + "/account/unlock"), cookie, Map.of()).andReturn().getResponse().getStatus();

        List<Integer> results = race(lockCall, unlockCall);
        // Both requests should finish with HTTP 200/409 without hanging or deadlock
        assertTrue(results.stream().allMatch(s -> s == 200 || s == 409));
    }

    private List<Integer> race(Callable<Integer> first, Callable<Integer> second) throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var gate = new CountDownLatch(1);
            var one = pool.submit(() -> {
                gate.await();
                return first.call();
            });
            var two = pool.submit(() -> {
                gate.await();
                return second.call();
            });
            gate.countDown();
            return List.of(one.get(30, TimeUnit.SECONDS), two.get(30, TimeUnit.SECONDS)).stream().sorted().toList();
        }
    }
}
