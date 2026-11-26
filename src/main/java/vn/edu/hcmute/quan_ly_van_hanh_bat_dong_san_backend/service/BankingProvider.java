package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.util.UUID;

public interface BankingProvider {
    enum Eligibility { SUPPORTED, UNSUPPORTED, UNKNOWN, UNAVAILABLE }
    enum Check { HEALTHY, UNAVAILABLE }

    record Account(String bankCode, String accountNumber, String accountType, String connectionMethod) {}
    record VerifiedLink(String externalId, String bankCode, String accountNumber) {}
    record Start(UUID sessionId, UUID sourceId, String code, Account account) {}

    String name();
    String mode();
    String connectionMethod();
    Eligibility eligibility(Account account);
    String start(Start request);
    Check check(String externalId);

    interface Cleanup {
        boolean abandon(UUID sessionId);
        boolean revoke(String externalId);
    }
}
