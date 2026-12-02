package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public interface PublicPaymentLinkService {

    CreatedLink createLink(UUID invoiceId);

    PublicInvoiceView getPaymentView(String rawToken);

    PaymentQRService.Transfer generateDynamicQr(String rawToken, BigDecimal customAmount);

    PaymentProofService.SubmitProofResult submitProof(
            String rawToken,
            String clientIp,
            MultipartFile file,
            BigDecimal expectedAmount,
            boolean confirmMismatch,
            boolean replacePending
    );

    record CreatedLink(UUID linkId, String token, String expiresAt) {}

    record PublicInvoiceView(
            String invoiceNumber,
            String roomCode,
            String buildingName,
            String maskedCustomerName,
            LocalDate fromDate,
            LocalDate toDate,
            LocalDate dueDate,
            BigDecimal total,
            BigDecimal paidAmount,
            BigDecimal remaining,
            String displayStatus,
            String pendingProofNotice,
            Long pendingProofAmount,
            PaymentQRService.Transfer transfer
    ) {}
}
