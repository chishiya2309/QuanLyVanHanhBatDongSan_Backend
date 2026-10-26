package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.UserActivity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthorizationService;
import java.util.*;

@TestConfiguration(proxyBeanMethods = false)
public class AuthTestConfiguration {
    @Bean @Primary public MutableClock mutableClock() { return new MutableClock(); }

    @Bean public org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy authTestMigrations(javax.sql.DataSource source) {
        return flyway -> {
            flyway.migrate();
            // Legacy property entities are linked from Host but have no Flyway migration yet.
            new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
                    new org.springframework.core.io.ClassPathResource("legacy-property-test-schema.sql")).execute(source);
        };
    }

    @RestController
    @TestComponent
    public static class TestResources {
        private final AuthorizationService authorization;
        private final JdbcTemplate jdbc;
        TestResources(AuthorizationService authorization, JdbcTemplate jdbc) {
            this.authorization = authorization;
            this.jdbc = jdbc;
        }

        @GetMapping("/api/test/customers/{id}") @UserActivity
        public Map<String, UUID> customer(@PathVariable UUID id, @AuthenticationPrincipal SessionIdentity identity) {
            UUID hostId = jdbc.queryForObject("select host_id from customers where id = ?", UUID.class, id);
            authorization.require(identity.principal(), new ResourceScope(hostId, id));
            return Map.of("id", id);
        }

        @GetMapping("/api/test/poll") public Map<String, Boolean> poll() { return Map.of("ok", true); }
    }
}
