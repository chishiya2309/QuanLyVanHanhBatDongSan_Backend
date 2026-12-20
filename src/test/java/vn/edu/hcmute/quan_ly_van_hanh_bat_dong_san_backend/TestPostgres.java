package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.SQLException;
import java.util.Locale;
import java.util.UUID;

public final class TestPostgres {
    private TestPostgres() {}

    public static void configure(DynamicPropertyRegistry registry, String suite) {
        String name = suite.toLowerCase(Locale.ROOT) + "_test";
        String url = System.getenv(suite + "_TEST_JDBC_URL");
        if (url != null && !url.isBlank()) {
            String host = suite.equals("UC39") ? "[^/]+" : "(?:127[.]0[.]0[.]1|localhost)(?::[0-9]+)?";
            if (!url.matches("jdbc:postgresql://" + host + "/" + name + "(?:_[A-Za-z0-9]+)?")) {
                throw new IllegalArgumentException("Invalid test database for " + suite);
            }
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> System.getenv().getOrDefault(suite + "_TEST_DB_USER", name));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault(suite + "_TEST_DB_PASSWORD", ""));
        } else if (DockerClientFactory.instance().isDockerAvailable()) {
            PostgreSQLContainer container = new PostgreSQLContainer("postgres:18-alpine");
            container.start();
            Runtime.getRuntime().addShutdownHook(new Thread(container::stop));
            registry.add("spring.datasource.url", container::getJdbcUrl);
            registry.add("spring.datasource.username", container::getUsername);
            registry.add("spring.datasource.password", container::getPassword);
        } else {
            // Spring caches contexts. Keep the server alive for the fork, with a fresh DB per context.
            EmbeddedPostgres server = LocalServer.INSTANCE;
            String database = "test_" + UUID.randomUUID().toString().replace("-", "");
            try (var connection = server.getPostgresDatabase().getConnection();
                 var statement = connection.createStatement()) {
                statement.execute("CREATE DATABASE " + database);
            } catch (SQLException e) {
                throw new IllegalStateException("Cannot create database for " + suite, e);
            }
            registry.add("spring.datasource.url", () -> server.getJdbcUrl("postgres", database));
            registry.add("spring.datasource.username", () -> "postgres");
            registry.add("spring.datasource.password", () -> "");
        }
    }

    private static class LocalServer {
        static final EmbeddedPostgres INSTANCE = start();

        private static EmbeddedPostgres start() {
            try {
                return EmbeddedPostgres.builder().setServerConfig("listen_addresses", "127.0.0.1").start();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}