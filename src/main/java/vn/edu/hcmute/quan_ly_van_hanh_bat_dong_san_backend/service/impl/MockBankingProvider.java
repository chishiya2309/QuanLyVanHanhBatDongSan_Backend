package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.springframework.web.util.UriComponentsBuilder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.BankingProvider;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public class MockBankingProvider implements BankingProvider, BankingProvider.Cleanup {
    public static final String PROVIDER_NAME = "MOCK";
    public static final String PROVIDER_MODE = "MOCK";
    public static final String ROUTE = "/api/v1/uc41/mock";

    private final Set<String> supportedBanks;
    private final String accountType;
    private final byte[] webhookKey;
    private final boolean available;
    private final boolean revocationAvailable;

    public MockBankingProvider(String supportedBanks, String accountType, String webhookKey,
                               boolean available, boolean revocationAvailable) {
        if (webhookKey.isBlank()) throw new IllegalArgumentException("UC41 mock webhook key is required");
        this.supportedBanks = Arrays.stream(supportedBanks.split(",")).map(String::strip)
                .filter(value -> !value.isEmpty()).collect(Collectors.toUnmodifiableSet());
        this.accountType = accountType.strip();
        this.webhookKey = webhookKey.getBytes(StandardCharsets.UTF_8);
        this.available = available;
        this.revocationAvailable = revocationAvailable;
    }

    @Override public String name() { return PROVIDER_NAME; }
    @Override public String mode() { return PROVIDER_MODE; }
    @Override public String connectionMethod() { return "SIMULATED_LINK"; }

    @Override
    public Eligibility eligibility(Account account) {
        if (!available || supportedBanks.isEmpty()) return Eligibility.UNAVAILABLE;
        if (account.bankCode() == null || account.connectionMethod() == null) return Eligibility.UNKNOWN;
        if (!supportedBanks.contains(account.bankCode()) || !connectionMethod().equals(account.connectionMethod())) {
            return Eligibility.UNSUPPORTED;
        }
        if (accountType.isEmpty()) return Eligibility.SUPPORTED; // Mock allowlist explicitly allows every account type.
        if (account.accountType() == null) return Eligibility.UNKNOWN;
        return accountType.equals(account.accountType()) ? Eligibility.SUPPORTED : Eligibility.UNSUPPORTED;
    }

    @Override
    public String start(Start request) {
        if (!available) throw new IllegalStateException("Mock provider unavailable");
        return UriComponentsBuilder.fromPath(ROUTE + "/sources/{sourceId}/sessions/{sessionId}/callback")
                .buildAndExpand(request.sourceId(), request.sessionId()).toUriString();
    }

    public VerifiedLink verify(String bankCode, String accountNumber, boolean granted) {
        if (!granted) return null;
        // The fixture uses a stable account identifier. It makes retries and duplicate-account tests deterministic.
        var accountKey = bankCode + ":" + accountNumber;
        return new VerifiedLink(UUID.nameUUIDFromBytes(accountKey.getBytes(StandardCharsets.UTF_8)).toString(),
                bankCode, accountNumber);
    }

    @Override public Check check(String externalId) { return available ? Check.HEALTHY : Check.UNAVAILABLE; }

    @Override public boolean abandon(UUID sessionId) { return true; }

    @Override public boolean revoke(String externalId) { return available && revocationAvailable; }

    public boolean acceptsWebhookKey(String key) {
        return MessageDigest.isEqual(webhookKey, key.getBytes(StandardCharsets.UTF_8));
    }
}
