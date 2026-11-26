package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.math.BigDecimal;
import java.util.UUID;

public interface PaymentQRService {
    Transfer transfer(UUID invoice, String lifecycle, InvoiceIssuanceService.Snapshot snapshot, String reference, BigDecimal remaining);

    record Transfer(String status, String bankName, String accountNumber, String accountHolder,
                    String reference, BigDecimal amount, String png, String instructionMessage) {
        public Transfer(String status, String bankName, String accountNumber, String accountHolder,
                        String reference, BigDecimal amount, String png) {
            this(status, bankName, accountNumber, accountHolder, reference, amount, png, null);
        }
    }
}
