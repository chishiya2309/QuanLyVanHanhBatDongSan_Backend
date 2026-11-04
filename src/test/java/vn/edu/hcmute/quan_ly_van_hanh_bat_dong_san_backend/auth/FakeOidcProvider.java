package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jwt.*;
import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

final class FakeOidcProvider {
    enum Scenario { VALID, BAD_NONCE, BAD_ISSUER, BAD_AUDIENCE, EXPIRED, WRONG_SIGNATURE }
    private final HttpServer server;
    private final RSAKey key;
    private final RSAKey otherKey;
    private String nonce;
    private String challenge;
    volatile Scenario scenario = Scenario.VALID;
    final AtomicInteger tokenRequests = new AtomicInteger();
    volatile boolean pkceVerified;
    volatile String email = "admin@gmail.com";
    volatile boolean emailVerified = true;
    volatile String hostedDomain;

    FakeOidcProvider() {
        try {
            key = key(); otherKey = key();
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/jwks", exchange -> reply(exchange, 200, new JWKSet(key.toPublicJWK()).toString()));
            server.createContext("/token", this::token);
            server.start();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    String issuer() { return "http://127.0.0.1:" + server.getAddress().getPort(); }
    void stop() { server.stop(0); }
    void reset() { email = "admin@gmail.com"; emailVerified = true; hostedDomain = null; scenario = Scenario.VALID; tokenRequests.set(0); pkceVerified = false; }
    Map<String, String> authorize(String redirect) {
        Map<String, String> query = form(URI.create(redirect).getRawQuery());
        nonce = query.get("nonce"); challenge = query.get("code_challenge");
        return query;
    }

    private void token(HttpExchange exchange) throws java.io.IOException {
        tokenRequests.incrementAndGet();
        try {
            Map<String, String> body = form(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String verifier = body.get("code_verifier");
            String computed = verifier == null ? null : Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
            pkceVerified = challenge != null && challenge.equals(computed);
            if (!pkceVerified) { reply(exchange, 400, "{\"error\":\"invalid_grant\"}"); return; }
            Instant now = Instant.now();
            var claims = new JWTClaimsSet.Builder().issuer(scenario == Scenario.BAD_ISSUER ? issuer() + "/wrong" : issuer())
                    .subject("google-subject-123").audience(scenario == Scenario.BAD_AUDIENCE ? "other-client" : "test-client")
                    .issueTime(Date.from(now.minusSeconds(5)))
                    .expirationTime(Date.from(scenario == Scenario.EXPIRED ? now.minusSeconds(3600) : now.plusSeconds(300)))
                    .claim("email", email).claim("email_verified", emailVerified).claim("hd", hostedDomain).claim("name", "Nguyễn Văn An")
                    .claim("nonce", scenario == Scenario.BAD_NONCE ? "wrong" : nonce).build();
            var token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(), claims);
            token.sign(new RSASSASigner(scenario == Scenario.WRONG_SIGNATURE ? otherKey : key));
            reply(exchange, 200, "{\"access_token\":\"transient-google-token\",\"token_type\":\"Bearer\","
                    + "\"expires_in\":300,\"scope\":\"openid email profile\",\"id_token\":\"" + token.serialize() + "\"}");
        } catch (Exception e) { reply(exchange, 500, "{\"error\":\"server_error\"}"); }
    }

    private static Map<String, String> form(String value) {
        Map<String, String> map = new HashMap<>();
        for (String pair : value.split("&")) {
            String[] parts = pair.split("=", 2);
            map.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8), parts.length == 2
                    ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "");
        }
        return map;
    }
    private static RSAKey key() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA"); generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        return new RSAKey.Builder((RSAPublicKey) pair.getPublic()).privateKey((RSAPrivateKey) pair.getPrivate()).keyID("test").build();
    }
    private static void reply(HttpExchange exchange, int status, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) { output.write(bytes); }
    }
}
