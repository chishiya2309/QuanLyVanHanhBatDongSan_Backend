package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import com.zaxxer.hikari.HikariConfig;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DatabasePoolConfigurationTest {
    @ParameterizedTest
    @ValueSource(strings = {"dev", "test", "prod"})
    void everyProfileInheritsTheSharedConnectionBudget(String profile) throws IOException {
        var pool = pool(profile, Map.of());
        assertEquals(3, pool.getMaximumPoolSize());
        assertEquals(1, pool.getMinimumIdle());
        assertEquals(60000, pool.getIdleTimeout());
        assertEquals("crm-backend-" + profile, pool.getDataSourceProperties().getProperty("ApplicationName"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"dev", "test", "prod"})
    void deploymentEnvironmentOverridesTheBudgetAndIdentifiesTheInstance(String profile) throws IOException {
        var pool = pool(profile, Map.of("DB_POOL_MAX_SIZE", "4", "DB_POOL_MIN_IDLE", "0",
                "DB_POOL_IDLE_TIMEOUT_MS", "90000", "DB_APPLICATION_NAME", "crm-" + profile + "-fixture"));
        assertEquals(4, pool.getMaximumPoolSize());
        assertEquals(0, pool.getMinimumIdle());
        assertEquals(90000, pool.getIdleTimeout());
        assertEquals("crm-" + profile + "-fixture", pool.getDataSourceProperties().getProperty("ApplicationName"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"dev", "test", "prod"})
    void standardSpringEnvironmentOverridesRemainVisible(String profile) throws IOException {
        var pool = pool(profile, Map.of("SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE", "5"));
        assertEquals(5, pool.getMaximumPoolSize());
        assertEquals(1, pool.getMinimumIdle());
    }

    private HikariConfig pool(String profile, Map<String, Object> overrides) throws IOException {
        var environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        var loader = new YamlPropertySourceLoader();
        for (var source : loader.load("shared", new ClassPathResource("application.yaml"))) {
            environment.getPropertySources().addFirst(source);
        }
        for (var source : loader.load(profile, new ClassPathResource("application-" + profile + ".yaml"))) {
            environment.getPropertySources().addFirst(source);
        }
        environment.getPropertySources().addFirst(new MapPropertySource("active-profile", Map.of("spring.profiles.active", profile)));
        environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource("systemEnvironment", overrides));
        return Binder.get(environment).bind("spring.datasource.hikari", HikariConfig.class).get();
    }
}
