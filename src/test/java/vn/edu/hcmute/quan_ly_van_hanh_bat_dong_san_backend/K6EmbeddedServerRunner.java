package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * Local-only launcher for k6 API performance tests (T7).
 * Starts Embedded PostgreSQL 18 + full Spring Boot application on localhost:8080
 * with Flyway migrations and zero external cloud DB dependencies.
 */
public final class K6EmbeddedServerRunner {
    private K6EmbeddedServerRunner() {}

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getProperty("k6.server.port", "8080"));
        EmbeddedPostgres pg = EmbeddedPostgres.builder()
                .setServerConfig("listen_addresses", "127.0.0.1")
                .start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { pg.close(); } catch (Exception ignored) {}
        }));

        String jdbcUrl = pg.getJdbcUrl("postgres", "postgres");
        String[] cliArgs = new String[] {
                "--server.port=" + port,
                "--spring.datasource.url=" + jdbcUrl,
                "--spring.datasource.username=postgres",
                "--spring.datasource.password=",
                "--spring.datasource.driver-class-name=org.postgresql.Driver",
                "--spring.datasource.hikari.maximum-pool-size=15",
                "--spring.flyway.enabled=true",
                "--spring.jpa.hibernate.ddl-auto=validate",
                "--app.auth.secure-cookies=false",
                "--server.servlet.session.cookie.secure=false",
                "--app.password-reset.brevo.api-key=k6-local-stub",
                "--app.password-reset.brevo.sender-email=noreply@rentops.local",
                "--app.profile.s3.enabled=false",
                "--app.profile.s3.bucket=k6-local",
                "--app.profile.s3.region=ap-southeast-1",
                "--app.profile.s3.url-ttl=15m"
        };

        new SpringApplicationBuilder(QuanLyVanHanhBatDongSanBackendApplication.class)
                .run(cliArgs);

        System.out.println("[K6-SERVER] READY on http://127.0.0.1:" + port);
    }
}
