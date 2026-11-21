package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto;

import java.util.UUID;

public record PaymentInstructions(UUID roomId, long policyVersion, boolean allowCash, boolean allowTransfer,
                                  CashRecipient cashRecipient, BankRecipient bankRecipient) {
    public record CashRecipient(UUID sourceId, String sourceName) {}
    public record BankRecipient(UUID sourceId, String sourceName, String bankCode, String bankName,
                                String accountNumber, String accountHolder) {}
}
