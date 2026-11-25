package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;

@Component
@ConditionalOnProperty(name = "app.uc41.bankhub.enabled", havingValue = "true")
public class BankHubSandbox {
    public static final String PROVIDER = "SEPAY_BANK_HUB";
    public static final String MODE = "SANDBOX";
    public static final String ROUTE = "/api/v1/uc41/bankhub/sandbox";
    public static final String LINK = "LINK_BANK_ACCOUNT";
    public static final String UNLINK = "UNLINK_BANK_ACCOUNT";
    public static final String REACTIVATE = "REACTIVATE_BANK_ACCOUNT";
    public static final Set<String> ACCOUNT_TYPES = Set.of("individual", "enterprise", "business_household");

    private final RestClient client;
    private final String clientId;
    private final String clientSecret;
    private final String webhookKey;
    private final String ipnKey;
    private final String hostedHost;
    private final String redirect;
    private final ZoneId linkZone;
    private final ZoneId transactionZone;
    private final Set<String> support;
    private final Clock clock;
    private Token token;

    @Autowired
    public BankHubSandbox(Clock clock, Environment environment,
                          @Value("${app.uc41.bankhub.client-id:}") String clientId,
                          @Value("${app.uc41.bankhub.client-secret:}") String clientSecret,
                          @Value("${app.uc41.bankhub.webhook-key:}") String webhookKey,
                          @Value("${app.uc41.bankhub.ipn-key:}") String ipnKey,
                          @Value("${app.uc41.bankhub.hosted-host:}") String hostedHost,
                          @Value("${app.uc41.bankhub.completion-url:}") String redirect,
                          @Value("${app.uc41.bankhub.link-time-zone:}") String linkZone,
                          @Value("${app.uc41.bankhub.transaction-time-zone:}") String transactionZone,
                          @Value("${app.uc41.bankhub.supported-accounts:}") String support,
                          @Value("${app.uc41.bankhub.bank-code-map:}") String bankCodeMap) {
        this(RestClient.builder(), clock, environment, clientId, clientSecret, webhookKey, ipnKey, hostedHost,
                redirect, linkZone, transactionZone, support, bankCodeMap);
    }

    BankHubSandbox(RestClient.Builder builder, Clock clock, Environment environment, String clientId,
                   String clientSecret, String webhookKey, String ipnKey, String hostedHost, String redirect,
                   String linkZone, String transactionZone, String support, String bankCodeMap) {
        if (environment.acceptsProfiles(Profiles.of("prod", "production"))
                || environment.getProperty("app.uc41.mock.enabled", Boolean.class, false)) {
            throw new IllegalStateException("Bank Hub Sandbox requires a non-production environment without Mock");
        }
        if (List.of(clientId, clientSecret, webhookKey, ipnKey, hostedHost, redirect, linkZone, support).stream()
                .anyMatch(value -> value.isBlank() || value.startsWith("REPLACE_")) || webhookKey.equals(ipnKey)) {
            throw new IllegalStateException("Missing or invalid Bank Hub Sandbox configuration");
        }
        requireCompletionUrl(redirect);
        var factory = new JdkClientHttpRequestFactory(java.net.http.HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3)).followRedirects(java.net.http.HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = builder.requestFactory(factory).baseUrl("https://bankhub-api-sandbox.sepay.vn").build();
        this.clock = clock;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.webhookKey = webhookKey;
        this.ipnKey = ipnKey;
        this.hostedHost = hostedHost;
        this.redirect = redirect;
        this.linkZone = ZoneId.of(linkZone);
        this.transactionZone = transactionZone.isBlank() ? null : ZoneId.of(transactionZone);
        this.support = Set.copyOf(Arrays.asList(support.toLowerCase(Locale.ROOT).split("\\s*,\\s*")));
        var codes = new HashMap<String, String>();
        for (String entry : bankCodeMap.split(",")) {
            if (entry.isBlank()) continue;
            var values = entry.strip().toUpperCase(Locale.ROOT).split(":", -1);
            if (values.length != 2 || values[0].isBlank() || values[1].isBlank())
                throw new IllegalArgumentException("Invalid Bank Hub bank mapping");
            codes.put(values[0], values[1]);
        }
        this.bankCodeMap = Map.copyOf(codes);
    }

    public boolean supports(String bank, String type) {
        return support.contains(bank.toLowerCase(Locale.ROOT) + ":" + type);
    }

    private final Map<String, String> bankCodeMap;

    public boolean acceptsWebhook(String secret) { return secretEquals(webhookKey, secret); }
    public boolean acceptsIpn(String secret) { return secretEquals("Apikey " + ipnKey, secret); }

    private static boolean secretEquals(String expected, String supplied) {
        return supplied != null && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }

    public boolean companyReady(UUID company) {
        var data = get("/v1/company/{xid}", company);
        var limit = data.path("configuration").path("transaction_amount");
        return company.toString().equals(data.path("xid").asText()) && "Active".equals(data.path("status").asText())
                && flag(data, "active") && ("Unlimited".equals(limit.asText()) || limit.asDouble(0) > 0);
    }

    public Account account(UUID account) {
        try {
            var data = get("/v1/bank-account/{xid}", account);
            return new Account(UUID.fromString(required(data, "xid")), UUID.fromString(required(data, "company_xid")),
                    normalizeBank(required(data, "bank_code")), required(data, "account_number"), flag(data, "active"),
                    flag(data, "bank_api_connected"));
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) return null;
            throw e;
        }
    }

    private String normalizeBank(String code) {
        String key = code.toUpperCase(Locale.ROOT);
        return bankCodeMap.getOrDefault(key, key);
    }

    public Link create(UUID company, String purpose, UUID account) {
        Map<String, Object> body = new HashMap<>();
        body.put("company_xid", company);
        body.put("purpose", purpose);
        body.put("completion_redirect_uri", redirect);
        body.put("language", "vi");
        body.put("is_mobile_app", 0);
        if (account != null) body.put("bank_account_xid", account);
        var result = authorized(bearer -> client.post().uri("/v1/link-token/create")
                .headers(h -> h.setBearerAuth(bearer)).body(body).retrieve().body(JsonNode.class));
        String url = required(result, "hosted_link_url");
        requireHttps(url, hostedHost);
        Instant expires = parseDate(required(result, "expires_at"), linkZone);
        if (expires == null || !expires.isAfter(clock.instant())) throw new IllegalStateException("Invalid Bank Hub link expiry");
        return new Link(UUID.fromString(required(result, "xid")), url, expires);
    }

    public void revoke(UUID linkToken) {
        try {
            authorized(bearer -> client.post().uri("/v1/link-token/revoke")
                    .headers(h -> h.setBearerAuth(bearer)).body(Map.of("link_token_xid", linkToken))
                    .retrieve().toBodilessEntity());
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() != 404) throw e;
        }
    }

    public JsonNode transactions(UUID company, UUID account, LocalDate from, LocalDate to, int page) {
        return authorized(bearer -> client.get().uri(uri -> uri.path("/v1/transaction")
                .queryParam("company_xid", company).queryParam("bank_account_xid", account)
                .queryParam("start_transaction_date", from).queryParam("end_transaction_date", to)
                .queryParam("transfer_type", "credit").queryParam("page", page).build())
                .headers(h -> h.setBearerAuth(bearer)).retrieve().body(JsonNode.class));
    }

    private JsonNode get(String path, UUID id) {
        return authorized(bearer -> Objects.requireNonNull(client.get().uri(path, id)
                .headers(h -> h.setBearerAuth(bearer)).retrieve().body(JsonNode.class)).path("data"));
    }

    private <T> T authorized(java.util.function.Function<String, T> request) {
        var cached = accessToken(null);
        try {
            return request.apply(cached.value());
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() != 401) throw e;
            return request.apply(accessToken(cached).value());
        }
    }

    private synchronized Token accessToken(Token rejected) {
        if (token != null && token != rejected && token.expiresAt().isAfter(clock.instant())) return token;
        var response = client.post().uri("/v1/token").headers(h -> h.setBasicAuth(clientId, clientSecret))
                .retrieve().body(JsonNode.class);
        String value = required(response, "access_token");
        long ttl = response.path("ttl").asLong(0);
        if (ttl <= 0) throw new IllegalStateException("Invalid Bank Hub access token TTL");
        return token = new Token(value, clock.instant().plusSeconds(Math.max(1, ttl - 15)));
    }

    public Instant transactionTime(String value) { return parseDate(value, transactionZone); }

    static Instant parseDate(String value, ZoneId localZone) {
        if (value == null || value.isBlank()) return null;
        try { return OffsetDateTime.parse(value).toInstant(); } catch (DateTimeException ignored) { }
        try {
            if (value.matches("\\d{10}")) return Instant.ofEpochSecond(Long.parseLong(value));
            if (value.matches("\\d{13}")) return Instant.ofEpochMilli(Long.parseLong(value));
            return localZone == null ? null : LocalDateTime.parse(value.replace(' ', 'T')).atZone(localZone).toInstant();
        } catch (DateTimeException ignored) { return null; }
    }

    static void requireHttps(String url, String expectedHost) {
        var uri = URI.create(url);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                || (expectedHost != null && !expectedHost.equalsIgnoreCase(uri.getHost()))) {
            throw new IllegalArgumentException("Invalid Bank Hub URL");
        }
    }

    static void requireCompletionUrl(String url) {
        var uri = URI.create(url);
        if (!"/funding-sources".equals(uri.getPath()) || uri.getRawQuery() != null || uri.getRawFragment() != null
                || uri.getUserInfo() != null || uri.getHost() == null) throw new IllegalArgumentException("Invalid UC41 completion URL");
        if ("http".equalsIgnoreCase(uri.getScheme())
                && ("localhost".equalsIgnoreCase(uri.getHost()) || "127.0.0.1".equals(uri.getHost()))) return;
        requireHttps(url, null);
    }

    private static boolean flag(JsonNode node, String field) {
        String value = node.path(field).asText();
        return "1".equals(value) || "true".equals(value);
    }

    private static String required(JsonNode node, String field) {
        String value = Objects.requireNonNull(node).path(field).asText("");
        if (value.isBlank()) throw new IllegalStateException("Missing Bank Hub field: " + field);
        return value;
    }

    public record Link(UUID xid, String url, Instant expiresAt) {}
    public record Account(UUID xid, UUID company, String bank, String number, boolean active, boolean connected) {}
    private record Token(String value, Instant expiresAt) {}
}
