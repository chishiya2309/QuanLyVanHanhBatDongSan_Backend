package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_proofs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentProof {

    public enum OcrStatus {
        SUCCESS,
        UNREADABLE,
        OCR_UNAVAILABLE
    }

    public enum MatchStatus {
        EXACT_MATCH,
        NEEDS_REVIEW,
        NEEDS_MANUAL_CHECK
    }

    public enum ProofStatus {
        PENDING_HOST_APPROVAL,
        APPROVED,
        REJECTED,
        REPLACED
    }

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "invoice_id", nullable = false, updatable = false)
    private UUID invoiceId;

    @Column(name = "host_id", nullable = false, updatable = false)
    private UUID hostId;

    @Column(name = "customer_id", updatable = false)
    private UUID customerId;

    @Column(name = "submitted_amount", nullable = false, updatable = false)
    private long submittedAmount;

    @Column(name = "storage_key", nullable = false, length = 500, updatable = false)
    private String storageKey;

    @Column(name = "file_hash", nullable = false, length = 64, updatable = false)
    private String fileHash;

    @Column(name = "bank_transaction_ref", length = 100, updatable = false)
    private String bankTransactionRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "ocr_status", nullable = false, length = 30, updatable = false)
    private OcrStatus ocrStatus;

    @Column(name = "ocr_extracted_amount", updatable = false)
    private Long ocrExtractedAmount;

    @Column(name = "ocr_extracted_account", length = 50, updatable = false)
    private String ocrExtractedAccount;

    @Column(name = "ocr_extracted_content", length = 500, updatable = false)
    private String ocrExtractedContent;

    @Column(name = "ocr_raw_text", columnDefinition = "text", updatable = false)
    private String ocrRawText;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_status", nullable = false, length = 30, updatable = false)
    private MatchStatus matchStatus;

    @Column(name = "mismatch_confirmed", nullable = false, updatable = false)
    private boolean mismatchConfirmed;

    @Column(name = "mismatch_detail", columnDefinition = "text", updatable = false)
    private String mismatchDetail;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ProofStatus status;

    @Column(name = "replaced_by_id")
    private UUID replacedById;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static PaymentProof submit(
            UUID id,
            UUID invoiceId,
            UUID hostId,
            UUID customerId,
            long submittedAmount,
            String storageKey,
            String fileHash,
            String bankTransactionRef,
            OcrStatus ocrStatus,
            Long ocrExtractedAmount,
            String ocrExtractedAccount,
            String ocrExtractedContent,
            String ocrRawText,
            MatchStatus matchStatus,
            boolean mismatchConfirmed,
            String mismatchDetail,
            Instant now
    ) {
        PaymentProof proof = new PaymentProof();
        proof.id = id != null ? id : UUID.randomUUID();
        proof.invoiceId = invoiceId;
        proof.hostId = hostId;
        proof.customerId = customerId;
        proof.submittedAmount = submittedAmount;
        proof.storageKey = storageKey;
        proof.fileHash = fileHash;
        proof.bankTransactionRef = bankTransactionRef;
        proof.ocrStatus = ocrStatus;
        proof.ocrExtractedAmount = ocrExtractedAmount;
        proof.ocrExtractedAccount = ocrExtractedAccount;
        proof.ocrExtractedContent = ocrExtractedContent;
        proof.ocrRawText = ocrRawText;
        proof.matchStatus = matchStatus;
        proof.mismatchConfirmed = mismatchConfirmed;
        proof.mismatchDetail = mismatchDetail;
        proof.status = ProofStatus.PENDING_HOST_APPROVAL;
        proof.createdAt = now;
        proof.updatedAt = now;
        return proof;
    }

    public void markReplaced(UUID replacedById, Instant now) {
        this.status = ProofStatus.REPLACED;
        this.replacedById = replacedById;
        this.updatedAt = now;
    }
}
