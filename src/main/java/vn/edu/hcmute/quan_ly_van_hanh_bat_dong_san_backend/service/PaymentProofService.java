package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import org.springframework.web.multipart.MultipartFile;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.MatchStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OcrStatus;

import java.math.BigDecimal;
import java.util.UUID;

public interface PaymentProofService {

    PaymentQRService.Transfer generateDynamicQr(UUID invoiceId, BigDecimal customAmount);

    PaymentQRService.Transfer generateDynamicQr(UUID invoiceId, UUID hostId, UUID customerId, BigDecimal customAmount);

    SubmitProofResult submitProof(
            UUID invoiceId,
            MultipartFile file,
            BigDecimal expectedAmount,
            boolean confirmMismatch,
            boolean replacePending
    );

    SubmitProofResult submitProof(
            UUID invoiceId,
            UUID hostId,
            UUID customerId,
            MultipartFile file,
            BigDecimal expectedAmount,
            boolean confirmMismatch,
            boolean replacePending
    );

    record OcrSummary(
            OcrStatus status,
            Long extractedAmount,
            String receiverAccount,
            String transferContent,
            String referenceCode
    ) {}

    record SubmitProofResult(
            String status,
            boolean requiresConfirmation,
            String message,
            UUID proofId,
            MatchStatus matchStatus,
            String mismatchWarning,
            OcrSummary ocr
    ) {}
}
