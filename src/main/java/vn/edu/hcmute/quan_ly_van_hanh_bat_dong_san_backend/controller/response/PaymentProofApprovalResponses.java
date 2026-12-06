package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.MatchStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OcrStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OverpaymentHandling;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.ProofStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class PaymentProofApprovalResponses {

    private PaymentProofApprovalResponses() {}

    public record PendingProofItemResponse(
            UUID proofId,
            UUID invoiceId,
            String invoiceNumber,
            UUID roomId,
            String roomCode,
            UUID buildingId,
            String buildingName,
            String customerName,
            long invoiceTotal,
            long alreadyPaid,
            long invoiceRemaining,
            long submittedAmount,
            Long ocrExtractedAmount,
            MatchStatus matchStatus,
            boolean canQuickApprove,
            Instant createdAt
    ) {}

    public record PendingProofPageResponse(
            List<PendingProofItemResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}

    public record BankSourceOption(
            UUID id,
            String name,
            String bankCode,
            String accountNumber,
            String accountHolder
    ) {}

    public record ProofComparisonCardResponse(
            UUID proofId,
            ProofStatus status,
            UUID invoiceId,
            String invoiceNumber,
            LocalDate dueDate,
            UUID roomId,
            String roomCode,
            UUID buildingId,
            String buildingName,
            UUID customerId,
            String customerName,
            long invoiceTotal,
            long alreadyPaid,
            long remainingAmount,
            long submittedAmount,
            OcrStatus ocrStatus,
            Long ocrExtractedAmount,
            String ocrExtractedAccount,
            String ocrExtractedContent,
            String bankTransactionRef,
            MatchStatus matchStatus,
            String mismatchDetail,
            String receiptImageUrl,
            boolean overpaymentDetected,
            long overpaymentAmount,
            UUID defaultBankSourceId,
            List<BankSourceOption> availableBankSources,
            Instant createdAt
    ) {}

    public record ApproveProofResponse(
            UUID proofId,
            UUID invoiceId,
            String invoiceNumber,
            String roomCode,
            UUID paymentId,
            UUID cashEntryId,
            UUID notificationReceiptId,
            long approvedAmount,
            long paidTotal,
            long remainingAmount,
            InvoicePaymentStatus invoicePaymentStatus,
            long overpaymentAmount,
            OverpaymentHandling overpaymentHandling,
            String overpaymentNote,
            Instant approvedAt,
            String message
    ) {}

    public record BatchApproveItemResult(
            UUID proofId,
            boolean success,
            UUID invoiceId,
            String roomCode,
            UUID paymentId,
            String errorCode,
            String message
    ) {}

    public record BatchApproveProofResponse(
            int totalRequested,
            int succeededCount,
            int failedCount,
            List<BatchApproveItemResult> results
    ) {}

    public record RejectProofResponse(
            UUID proofId,
            UUID invoiceId,
            ProofStatus status,
            String rejectionReason,
            Instant rejectedAt,
            UUID notificationReceiptId,
            String message
    ) {}
}
