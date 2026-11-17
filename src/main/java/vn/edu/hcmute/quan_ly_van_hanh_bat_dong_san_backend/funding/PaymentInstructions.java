package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding;

import java.util.UUID;

/** Immutable values to persist on issuance, never resolve recipient information through source IDs. */
public record PaymentInstructions(UUID roomId, long policyVersion, boolean allowCash, boolean allowTransfer,
                                  CashRecipient cashRecipient, BankRecipient bankRecipient) {
    public record CashRecipient(UUID sourceId, String sourceName) {}
    public record BankRecipient(UUID sourceId, String sourceName, String bankCode, String bankName,
                                String accountNumber, String accountHolder) {}
}
