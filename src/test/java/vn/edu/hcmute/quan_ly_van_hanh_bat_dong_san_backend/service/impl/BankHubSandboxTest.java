package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class BankHubSandboxTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-10-21T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void usesSandboxEndpointsRefreshesTokenAndReadsNestedCompanyConfiguration() {
        var id = UUID.randomUUID();
        var tokens = new AtomicInteger();
        var companies = new AtomicInteger();
        var builder = RestClient.builder().requestInterceptor((request, body, execution) -> {
            assertEquals("bankhub-api-sandbox.sepay.vn", request.getURI().getHost());
            if (request.getURI().getPath().equals("/v1/token")) {
                assertEquals(HttpMethod.POST, request.getMethod());
                assertTrue(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION).startsWith("Basic "));
                assertEquals(0, body.length);
                return response(HttpStatus.CREATED, "{\"access_token\":\"token" + tokens.incrementAndGet() + "\",\"ttl\":60}");
            }
            assertEquals("/v1/company/" + id, request.getURI().getPath());
            if (companies.incrementAndGet() == 1) return response(HttpStatus.UNAUTHORIZED, "{}");
            assertEquals("Bearer token2", request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
            return response(HttpStatus.OK, """
                    {"data":{"xid":"%s","status":"Active","active":"1","configuration":{"transaction_amount":"Unlimited"}}}
                    """.formatted(id));
        });
        var bank = client(builder, new StandardEnvironment());
        assertTrue(bank.companyReady(id));
        assertTrue(bank.companyReady(id));
        assertEquals(2, tokens.get());
        assertEquals(3, companies.get());
    }

    @Test
    void validatesHostedUrlAndKeepsUnknownTimeUntrusted() {
        var company = UUID.randomUUID();
        var account = UUID.randomUUID();
        var id = UUID.randomUUID();
        var builder = RestClient.builder().requestInterceptor((request, body, execution) -> {
            if ("/v1/token".equals(request.getURI().getPath()))
                return response(HttpStatus.CREATED, "{\"access_token\":\"sandbox-test\",\"ttl\":60}");
            assertEquals("/v1/link-token/create", request.getURI().getPath());
            var json = new String(body, StandardCharsets.UTF_8);
            assertTrue(json.contains(company.toString()));
            assertTrue(json.contains(account.toString()));
            assertTrue(json.contains("UNLINK_BANK_ACCOUNT"));
            return response(HttpStatus.CREATED, """
                    {"xid":"%s","hosted_link_url":"https://links.example.test/session","expires_at":"2026-10-21 07:05:00"}
                    """.formatted(id));
        });
        var bank = client(builder, new StandardEnvironment());
        assertEquals(Instant.parse("2026-10-21T00:05:00Z"), bank.create(company, BankHubSandbox.UNLINK, account).expiresAt());
        assertNull(bank.transactionTime("2026-10-21 07:05:00"));
        assertEquals(Instant.parse("2026-10-21T00:05:00Z"), bank.transactionTime("2026-10-21T07:05:00+07:00"));
        assertThrows(IllegalArgumentException.class,
                () -> BankHubSandbox.requireHttps("https://links.example.test.evil.test/session", "links.example.test"));
        assertTrue(bank.acceptsWebhook("lifecycle"));
        assertFalse(bank.acceptsIpn("Apikey lifecycle"));
        assertTrue(bank.acceptsIpn("Apikey ipn"));
    }

    @Test
    void rejectsProductionProfile() {
        var prod = new StandardEnvironment();
        prod.setActiveProfiles("local", "prod");
        assertThrows(IllegalStateException.class, () -> client(RestClient.builder(), prod));
    }

    private BankHubSandbox client(RestClient.Builder builder, StandardEnvironment environment) {
        return new BankHubSandbox(builder, clock, environment, "test-id", "test-secret", "lifecycle", "ipn",
                "links.example.test", "http://localhost:3000/funding-sources", "Asia/Ho_Chi_Minh", "",
                "VCB:individual", "");
    }

    private static MockClientHttpResponse response(HttpStatus status, String json) {
        var reply = new MockClientHttpResponse(json.getBytes(StandardCharsets.UTF_8), status);
        reply.getHeaders().set(HttpHeaders.CONTENT_TYPE, "application/json");
        return reply;
    }
}
