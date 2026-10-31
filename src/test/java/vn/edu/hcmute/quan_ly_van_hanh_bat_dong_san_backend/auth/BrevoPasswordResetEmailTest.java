package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PasswordResetEmailService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.BrevoPasswordResetEmailServiceImpl;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class BrevoPasswordResetEmailTest {
    private HttpServer server;
    private ExecutorService executor;
    private int responseStatus;
    private long delayMillis;
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> key = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();
    private final AuthProperties auth = new AuthProperties("crm", "web", "", "", "https://app.example.test",
            "https://app.example.test/auth/callback", true, false);

    @BeforeEach void start() throws Exception {
        responseStatus = 201; delayMillis = 0;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(executor);
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            key.set(exchange.getRequestHeaders().getFirst("api-key"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                if (delayMillis > 0) Thread.sleep(delayMillis);
                exchange.sendResponseHeaders(responseStatus, -1);
            } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            finally { exchange.close(); }
        });
        server.start();
    }

    @AfterEach void stop() { server.stop(0); executor.shutdownNow(); }

    @Test void sendsOnlyTransactionalEmailWithConfiguredSenderRecipientAndFragment() {
        service(Duration.ofSeconds(2)).send("login@example.test", "test-reset-token");
        assertEquals("POST /v3/smtp/email", path.get());
        assertEquals("test-api-key", key.get());
        var payload = JsonMapper.builder().build().readTree(body.get());
        assertEquals("sender@example.test", payload.at("/sender/email").asText());
        assertEquals("CRM", payload.at("/sender/name").asText());
        assertEquals("login@example.test", payload.at("/to/0/email").asText());
        assertTrue(payload.get("htmlContent").asText().contains("https://app.example.test/reset-password#token=test-reset-token"));
        assertTrue(payload.get("htmlContent").asText().contains("30 phút"));
        assertEquals("Đặt lại mật khẩu RentOps", payload.get("subject").asText());
        assertTrue(payload.get("textContent").asText().contains("https://app.example.test/reset-password#token=test-reset-token"));
        assertTrue(payload.get("textContent").asText().contains("Nếu bạn không gửi yêu cầu này"));
        assertFalse(payload.has("templateId")); assertFalse(payload.has("password"));
    }

    @ParameterizedTest @ValueSource(ints = {202, 302, 400, 401, 429, 500})
    void rejectsUnexpectedStatusWithoutFollowingRedirects(int status) {
        responseStatus = status;
        assertThrows(RuntimeException.class, () -> service(Duration.ofSeconds(2)).send("login@example.test", "test-token"));
    }

    @Test void enforcesReadTimeout() {
        delayMillis = 500;
        assertThrows(RuntimeException.class, () -> service(Duration.ofMillis(50)).send("login@example.test", "test-token"));
    }

    @Test void validatesResetUrlAndProtectsConfigurationToString() {
        for (String url : new String[]{"https://evil.example/reset", "https://app.example.test/reset?x=1",
                "https://app.example.test/reset#token=x", "https://user@app.example.test/reset", "http://app.example.test/reset"})
            assertThrows(IllegalArgumentException.class, () -> new PasswordResetProperties(url, null).frontendUri(auth));
        var defaults = new PasswordResetProperties(null, null);
        assertEquals(URI.create("https://app.example.test/reset-password"), defaults.frontendUri(auth));
        assertEquals(Duration.ofSeconds(3), defaults.brevo().connectTimeout());
        assertEquals(Duration.ofSeconds(5), defaults.brevo().readTimeout());
        assertFalse(properties(Duration.ofSeconds(1)).toString().contains("test-api-key"));
        assertEquals("RentOps", defaults.brevo().senderName());
        assertEquals("RentOps", new PasswordResetProperties.Brevo(null, null, "  ", null, null, null).senderName());
    }

    private PasswordResetProperties properties(Duration readTimeout) {
        return new PasswordResetProperties(null, new PasswordResetProperties.Brevo("test-api-key", "sender@example.test", "CRM",
                URI.create("http://127.0.0.1:" + server.getAddress().getPort()), Duration.ofSeconds(1), readTimeout));
    }

    private PasswordResetEmailService service(Duration timeout) {
        var properties = properties(timeout);
        return new BrevoPasswordResetEmailServiceImpl(new PasswordResetConfig().brevoPasswordResetClient(properties, auth), properties, auth);
    }
}
