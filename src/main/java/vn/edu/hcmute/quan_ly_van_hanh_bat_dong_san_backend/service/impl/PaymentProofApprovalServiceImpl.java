package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentProofApprovalRequests.ApproveProofRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentProofApprovalRequests.BatchApproveProofRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentProofApprovalRequests.RejectProofRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.ApproveProofResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.BankSourceOption;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.BatchApproveItemResult;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.BatchApproveProofResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.PendingProofItemResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.ProofComparisonCardResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentProofApprovalResponses.RejectProofResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Payment;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.MatchStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OverpaymentHandling;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.ProofStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashPaymentStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentProofApprovalRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentProofApprovalRepository.ApprovalInvoiceContext;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentProofApprovalRepository.PendingProofRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentProofRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceCashLedger;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.PaymentConfirmedEvent;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.PaymentMethodType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.PaymentProofRejectedEvent;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofApprovalService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofStorageService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class PaymentProofApprovalServiceImpl implements PaymentProofApprovalService {

    static final String MSG_ALREADY_PROCESSED = "Biên lai này đã được xử lý trước đó";
    static final String MSG_ALREADY_SETTLED = "Hóa đơn này đã được tất toán trước đó. Vui lòng kiểm tra lại để tránh thu trùng tiền của khách";
    static final String MSG_SYSTEM_ERROR = "Không thể xử lý lúc này do lỗi hệ thống. Vui lòng thử lại sau";
    static final String MSG_LOCK_CONFLICT = "Hóa đơn đang được xử lý bởi một giao dịch khác. Vui lòng thử lại sau giây lát.";
    static final String MSG_BANK_SOURCE_UNAVAILABLE = "Tài khoản ngân hàng nhận tiền không khả dụng hoặc đã ngừng hoạt động. Vui lòng chọn tài khoản ngân hàng khác.";
    static final String MSG_BATCH_REQUIRES_EXACT_MATCH = "Duyệt nhanh hàng loạt chỉ áp dụng cho biên lai có trạng thái Khớp 100%.";

    private final PaymentProofRepository proofRepository;
    private final PaymentProofApprovalRepository approvalRepository;
    private final CashPaymentStore cashPaymentStore;
    private final FundingSourceRepository fundingSourceRepository;
    private final InvoiceCashLedger invoiceCashLedger;
    private final NotificationService notificationService;
    private final PaymentProofStorageService storageService;
    private final ProvisionalAccess access;
    private final EntityManager entityManager;
    private final TransactionTemplate requiresNewTx;
    private final Clock clock;

    public PaymentProofApprovalServiceImpl(
            PaymentProofRepository proofRepository,
            PaymentProofApprovalRepository approvalRepository,
            CashPaymentStore cashPaymentStore,
            FundingSourceRepository fundingSourceRepository,
            InvoiceCashLedger invoiceCashLedger,
            NotificationService notificationService,
            PaymentProofStorageService storageService,
            ProvisionalAccess access,
            EntityManager entityManager,
            PlatformTransactionManager transactionManager,
            Clock clock
    ) {
        this.proofRepository = proofRepository;
        this.approvalRepository = approvalRepository;
        this.cashPaymentStore = cashPaymentStore;
        this.fundingSourceRepository = fundingSourceRepository;
        this.invoiceCashLedger = invoiceCashLedger;
        this.notificationService = notificationService;
        this.storageService = storageService;
        this.access = access;
        this.entityManager = entityManager;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PendingProofItemResponse> listPendingProofs(
            UUID buildingId,
            UUID roomId,
            MatchStatus matchStatus,
            Pageable pageable
    ) {
        Actor actor = access.require(AccountRole.HOST);
        String matchStatusParam = matchStatus != null ? matchStatus.name() : null;
        return approvalRepository.findPendingProofs(actor.hostId(), buildingId, roomId, matchStatusParam, pageable)
                .map(this::toPendingItem);
    }

    @Override
    @Transactional(readOnly = true)
    public ProofComparisonCardResponse getProofComparisonCard(UUID proofId) {
        Actor actor = access.require(AccountRole.HOST);
        PaymentProof proof = loadOwnedProof(proofId, actor.hostId());
        ApprovalInvoiceContext invoice = loadInvoiceContext(proof.getInvoiceId(), actor.hostId());

        long total = invoice.getTotal() != null ? invoice.getTotal() : 0L;
        long paid = toWholeLong(invoice.getPaid());
        long remaining = Math.max(0L, total - paid);
        long comparedAmount = proof.getOcrExtractedAmount() != null
                ? proof.getOcrExtractedAmount()
                : proof.getSubmittedAmount();
        long overpaymentAmount = remaining > 0L && comparedAmount > remaining
                ? comparedAmount - remaining
                : 0L;

        List<BankSourceOption> bankSources = fundingSourceRepository
                .list(actor.hostId(), FundingType.BANK, true)
                .stream()
                .map(this::toBankSourceOption)
                .toList();

        return new ProofComparisonCardResponse(
                proof.getId(),
                proof.getStatus(),
                proof.getInvoiceId(),
                invoice.getNumber(),
                invoice.getDueDate(),
                invoice.getRoomId(),
                invoice.getRoomCode(),
                invoice.getBuildingId(),
                invoice.getBuildingName(),
                invoice.getCustomerId(),
                invoice.getCustomerName(),
                total,
                paid,
                remaining,
                proof.getSubmittedAmount(),
                proof.getOcrStatus(),
                proof.getOcrExtractedAmount(),
                proof.getOcrExtractedAccount(),
                proof.getOcrExtractedContent(),
                proof.getBankTransactionRef(),
                proof.getMatchStatus(),
                proof.getMismatchDetail(),
                storageService.presign(proof.getStorageKey()),
                overpaymentAmount > 0L,
                overpaymentAmount,
                invoice.getBankDefaultId(),
                bankSources,
                proof.getCreatedAt()
        );
    }

    @Override
    @Transactional
    public ApproveProofResponse approveProof(UUID proofId, ApproveProofRequest request) {
        Actor actor = access.require(AccountRole.HOST);
        ApproveProofRequest effectiveRequest = request != null ? request : ApproveProofRequest.empty();
        return executeApproveInCurrentTx(actor, proofId, effectiveRequest, false);
    }

    @Override
    public BatchApproveProofResponse batchApproveProofs(BatchApproveProofRequest request) {
        Actor actor = access.require(AccountRole.HOST);
        List<UUID> uniqueIds = new ArrayList<>(new LinkedHashSet<>(request.proofIds()));
        List<BatchApproveItemResult> results = new ArrayList<>(uniqueIds.size());
        int succeeded = 0;

        for (UUID proofId : uniqueIds) {
            try {
                ApproveProofResponse approved = requiresNewTx.execute(status ->
                        executeApproveInCurrentTx(actor, proofId, ApproveProofRequest.empty(), true));
                if (approved == null) {
                    results.add(new BatchApproveItemResult(
                            proofId, false, null, null, null, "SYSTEM_ERROR", MSG_SYSTEM_ERROR));
                    continue;
                }
                succeeded++;
                results.add(new BatchApproveItemResult(
                        proofId,
                        true,
                        approved.invoiceId(),
                        approved.roomCode(),
                        approved.paymentId(),
                        null,
                        approved.message()
                ));
            } catch (FundingFailure failure) {
                results.add(new BatchApproveItemResult(
                        proofId, false, null, null, null, failure.getCode(), failure.getMessage()));
            } catch (RuntimeException ex) {
                log.error("UC46 batch approve failed for proofId={}", proofId, ex);
                results.add(new BatchApproveItemResult(
                        proofId, false, null, null, null, "SYSTEM_ERROR", MSG_SYSTEM_ERROR));
            }
        }

        return new BatchApproveProofResponse(
                uniqueIds.size(),
                succeeded,
                uniqueIds.size() - succeeded,
                results
        );
    }

    @Override
    @Transactional
    public RejectProofResponse rejectProof(UUID proofId, RejectProofRequest request) {
        Actor actor = access.require(AccountRole.HOST);
        PaymentProof proof = lockOwnedProof(proofId, actor.hostId());

        if (proof.getStatus() != ProofStatus.PENDING_HOST_APPROVAL) {
            throw FundingFailure.conflict("PROOF_ALREADY_PROCESSED", MSG_ALREADY_PROCESSED);
        }

        String trimmedReason = request.reason().trim();
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        proof.reject(actor.accountId(), now, trimmedReason);
        proofRepository.saveAndFlush(proof);

        ApprovalInvoiceContext invoice = approvalRepository
                .findInvoiceContext(proof.getInvoiceId(), actor.hostId())
                .orElse(null);

        UUID customerId = proof.getCustomerId() != null
                ? proof.getCustomerId()
                : (invoice != null ? invoice.getCustomerId() : null);

        UUID notificationReceiptId = notificationService.notifyPaymentProofRejected(new PaymentProofRejectedEvent(
                proof.getId(),
                proof.getInvoiceId(),
                actor.hostId(),
                customerId,
                invoice != null ? invoice.getNumber() : null,
                invoice != null ? invoice.getRoomCode() : null,
                invoice != null ? invoice.getBuildingName() : null,
                trimmedReason
        ));

        String roomCode = invoice != null ? invoice.getRoomCode() : "";
        String message = roomCode.isBlank()
                ? "Đã từ chối biên lai chuyển khoản."
                : "Đã từ chối biên lai chuyển khoản Phòng " + roomCode + ".";

        return new RejectProofResponse(
                proof.getId(),
                proof.getInvoiceId(),
                proof.getStatus(),
                trimmedReason,
                now,
                notificationReceiptId,
                message
        );
    }

    private ApproveProofResponse executeApproveInCurrentTx(
            Actor actor,
            UUID proofId,
            ApproveProofRequest request,
            boolean batchMode
    ) {
        UUID hostId = actor.hostId();
        PaymentProof initialProof = loadOwnedProof(proofId, hostId);
        UUID invoiceId = initialProof.getInvoiceId();

        // Fixed lock order: invoices -> payment_proofs -> funding_sources (matches UC41 CashPaymentServiceImpl)
        if (!cashPaymentStore.lockInvoice(invoiceId, hostId)) {
            throw FundingFailure.conflict("INVOICE_LOCK_CONFLICT", MSG_LOCK_CONFLICT);
        }

        PaymentProof proof = lockOwnedProof(proofId, hostId);
        if (proof.getStatus() != ProofStatus.PENDING_HOST_APPROVAL) {
            throw FundingFailure.conflict("PROOF_ALREADY_PROCESSED", MSG_ALREADY_PROCESSED);
        }
        if (batchMode && proof.getMatchStatus() != MatchStatus.EXACT_MATCH) {
            throw FundingFailure.conflict("BATCH_REQUIRES_EXACT_MATCH", MSG_BATCH_REQUIRES_EXACT_MATCH);
        }

        ApprovalInvoiceContext invoice = loadInvoiceContext(invoiceId, hostId);
        if (!"ISSUED".equals(invoice.getLifecycle()) || invoice.getTotal() == null) {
            throw FundingFailure.conflict("INVOICE_NOT_ISSUED", "Hóa đơn chưa được phát hành hoặc không còn hiệu lực.");
        }

        long alreadyPaid = toWholeLong(invoice.getPaid());
        long remaining = Math.max(0L, invoice.getTotal() - alreadyPaid);
        if (remaining <= 0L) {
            throw FundingFailure.conflict("INVOICE_ALREADY_SETTLED", MSG_ALREADY_SETTLED);
        }

        AmountResolution amounts = resolvePaymentAmounts(proof, request, remaining);
        FundingSource bankSource = resolveAndLockBankSource(hostId, request.fundingSourceId(), invoice.getBankDefaultId());

        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        boolean partial = amounts.paymentAmount() < remaining;
        String entryNote = buildCashEntryNote(invoice, invoiceId, hostId, partial);
        String paymentNote = buildPaymentNote(proof, amounts);

        Payment payment = Payment.confirmedBankTransfer(hostId, bankSource, invoiceId, amounts.paymentAmount(), now, paymentNote);
        entityManager.persist(payment);
        entityManager.flush();

        UUID cashEntryId = invoiceCashLedger.record(
                payment.getId(),
                new InvoiceCashLedger.Scope(invoice.getAreaId(), invoice.getBuildingId(), invoice.getRoomId()),
                entryNote,
                now
        );
        entityManager.flush();

        proof.approve(
                actor.accountId(),
                now,
                amounts.paymentAmount(),
                payment.getId(),
                amounts.overpaymentAmount(),
                amounts.overpaymentHandling(),
                amounts.overpaymentNote()
        );
        proofRepository.saveAndFlush(proof);

        long updatedPaid = alreadyPaid + amounts.paymentAmount();
        long updatedRemaining = Math.max(0L, invoice.getTotal() - updatedPaid);
        InvoicePaymentStatus nextStatus = updatedRemaining == 0L
                ? InvoicePaymentStatus.PAID
                : InvoicePaymentStatus.PARTIALLY_PAID;

        UUID customerId = proof.getCustomerId() != null ? proof.getCustomerId() : invoice.getCustomerId();
        UUID receiptId = notificationService.notifyPaymentConfirmed(new PaymentConfirmedEvent(
                payment.getId(),
                invoiceId,
                hostId,
                customerId,
                invoice.getNumber(),
                invoice.getRoomCode(),
                invoice.getBuildingName(),
                BigDecimal.valueOf(amounts.paymentAmount()),
                PaymentMethodType.BANK_TRANSFER,
                now,
                BigDecimal.valueOf(updatedPaid),
                BigDecimal.valueOf(updatedRemaining),
                nextStatus,
                invoice.getDueDate()
        ));

        return new ApproveProofResponse(
                proof.getId(),
                invoiceId,
                invoice.getNumber(),
                invoice.getRoomCode(),
                payment.getId(),
                cashEntryId,
                receiptId,
                amounts.paymentAmount(),
                updatedPaid,
                updatedRemaining,
                nextStatus,
                amounts.overpaymentAmount(),
                amounts.overpaymentHandling(),
                amounts.overpaymentNote(),
                now,
                "Đã gạch nợ hóa đơn Phòng " + invoice.getRoomCode() + " thành công"
        );
    }

    private AmountResolution resolvePaymentAmounts(
            PaymentProof proof,
            ApproveProofRequest request,
            long remaining
    ) {
        long effectiveAmount;
        if (request.actualReceivedAmount() != null) {
            effectiveAmount = parseWholeVnd(request.actualReceivedAmount());
            if (effectiveAmount <= 0L) {
                throw FundingFailure.invalid("actualReceivedAmount", "Số tiền thực nhận phải lớn hơn 0 VND.");
            }
        } else {
            effectiveAmount = proof.getSubmittedAmount();
        }

        if (effectiveAmount > remaining) {
            long overpayment = effectiveAmount - remaining;
            if (request.overpaymentHandling() == null) {
                throw FundingFailure.conflict(
                        "OVERPAYMENT_HANDLING_REQUIRED",
                        "Số tiền chuyển khoản vượt quá dư nợ hóa đơn (thừa " + overpayment
                                + " VND). Vui lòng chọn phương án xử lý tiền thừa trước khi xác nhận tất toán."
                );
            }
            String note = request.overpaymentNote() != null && !request.overpaymentNote().isBlank()
                    ? request.overpaymentNote().trim()
                    : null;
            return new AmountResolution(remaining, overpayment, request.overpaymentHandling(), note);
        }

        return new AmountResolution(effectiveAmount, 0L, null, null);
    }

    private FundingSource resolveAndLockBankSource(UUID hostId, UUID requestedSourceId, UUID defaultBankSourceId) {
        UUID sourceId = requestedSourceId != null ? requestedSourceId : defaultBankSourceId;
        if (sourceId == null) {
            List<FundingSource> activeBanks = fundingSourceRepository.list(hostId, FundingType.BANK, true);
            if (activeBanks.size() == 1) {
                sourceId = activeBanks.getFirst().getId();
            } else {
                throw FundingFailure.conflict("BANK_SOURCE_UNAVAILABLE", MSG_BANK_SOURCE_UNAVAILABLE);
            }
        }

        FundingSource source = fundingSourceRepository.lock(hostId, sourceId)
                .orElseThrow(() -> FundingFailure.conflict("BANK_SOURCE_UNAVAILABLE", MSG_BANK_SOURCE_UNAVAILABLE));

        if (!source.isActive() || source.getType() != FundingType.BANK) {
            throw FundingFailure.conflict("BANK_SOURCE_UNAVAILABLE", MSG_BANK_SOURCE_UNAVAILABLE);
        }
        return source;
    }

    private PaymentProof loadOwnedProof(UUID proofId, UUID hostId) {
        return proofRepository.findByIdAndHostId(proofId, hostId)
                .orElseThrow(() -> proofRepository.existsByIdAndHostIdNot(proofId, hostId)
                        ? new FundingFailure(HttpStatus.FORBIDDEN, "PROOF_ACCESS_DENIED",
                                "Bạn không có quyền truy cập biên lai này.")
                        : new FundingFailure(HttpStatus.NOT_FOUND, "PROOF_NOT_FOUND",
                                "Không tìm thấy biên lai thanh toán."));
    }

    private PaymentProof lockOwnedProof(UUID proofId, UUID hostId) {
        return proofRepository.lockByIdAndHostId(proofId, hostId)
                .orElseThrow(() -> proofRepository.existsByIdAndHostIdNot(proofId, hostId)
                        ? new FundingFailure(HttpStatus.FORBIDDEN, "PROOF_ACCESS_DENIED",
                                "Bạn không có quyền truy cập biên lai này.")
                        : new FundingFailure(HttpStatus.NOT_FOUND, "PROOF_NOT_FOUND",
                                "Không tìm thấy biên lai thanh toán."));
    }

    private ApprovalInvoiceContext loadInvoiceContext(UUID invoiceId, UUID hostId) {
        return approvalRepository.findInvoiceContext(invoiceId, hostId)
                .orElseThrow(() -> new FundingFailure(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND",
                        "Không tìm thấy hóa đơn liên kết với biên lai."));
    }

    private String buildCashEntryNote(ApprovalInvoiceContext invoice, UUID invoiceId, UUID hostId, boolean partial) {
        if (partial) {
            long installment = approvalRepository.countConfirmedPayments(invoiceId, hostId) + 1L;
            return "Thu chuyển khoản đợt " + installment + " cho hóa đơn " + invoice.getNumber()
                    + " - Phòng " + invoice.getRoomCode();
        }
        return "Thu chuyển khoản hóa đơn " + invoice.getNumber() + " - Phòng " + invoice.getRoomCode();
    }

    private String buildPaymentNote(PaymentProof proof, AmountResolution amounts) {
        StringBuilder sb = new StringBuilder("Duyệt biên lai chuyển khoản #").append(proof.getId());
        if (proof.getBankTransactionRef() != null && !proof.getBankTransactionRef().isBlank()) {
            sb.append(" (Mã GD: ").append(proof.getBankTransactionRef()).append(')');
        }
        if (amounts.overpaymentAmount() > 0L) {
            sb.append(" | Tiền thừa: ").append(amounts.overpaymentAmount()).append(" VND (")
                    .append(amounts.overpaymentHandling().name()).append(')');
            if (amounts.overpaymentNote() != null) {
                sb.append(" - ").append(amounts.overpaymentNote());
            }
        }
        String result = sb.toString();
        return result.length() <= 500 ? result : result.substring(0, 500);
    }

    private PendingProofItemResponse toPendingItem(PendingProofRow row) {
        long total = row.getInvoiceTotal() != null ? row.getInvoiceTotal() : 0L;
        long paid = toWholeLong(row.getAlreadyPaid());
        long remaining = Math.max(0L, total - paid);
        MatchStatus matchStatus = MatchStatus.valueOf(row.getMatchStatus());
        boolean canQuickApprove = matchStatus == MatchStatus.EXACT_MATCH
                && remaining > 0L
                && row.getSubmittedAmount() == remaining;

        return new PendingProofItemResponse(
                row.getProofId(),
                row.getInvoiceId(),
                row.getInvoiceNumber(),
                row.getRoomId(),
                row.getRoomCode(),
                row.getBuildingId(),
                row.getBuildingName(),
                row.getCustomerName(),
                total,
                paid,
                remaining,
                row.getSubmittedAmount(),
                row.getOcrExtractedAmount(),
                matchStatus,
                canQuickApprove,
                row.getCreatedAt()
        );
    }

    private BankSourceOption toBankSourceOption(FundingSource source) {
        var details = source.getBankDetails();
        return new BankSourceOption(
                source.getId(),
                source.getName(),
                details != null ? details.getBankCode() : null,
                details != null ? details.getAccountNumber() : null,
                details != null ? details.getAccountHolder() : null
        );
    }

    private static long toWholeLong(BigDecimal value) {
        return value == null ? 0L : value.longValue();
    }

    private static long parseWholeVnd(BigDecimal value) {
        try {
            return value.longValueExact();
        } catch (ArithmeticException ex) {
            throw FundingFailure.invalid("actualReceivedAmount", "Số tiền thực nhận phải là số nguyên VND hợp lệ.");
        }
    }

    private record AmountResolution(
            long paymentAmount,
            long overpaymentAmount,
            OverpaymentHandling overpaymentHandling,
            String overpaymentNote
    ) {}
}
