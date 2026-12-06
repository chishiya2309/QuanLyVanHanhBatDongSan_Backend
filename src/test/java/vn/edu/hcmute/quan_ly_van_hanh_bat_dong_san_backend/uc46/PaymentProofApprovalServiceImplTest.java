package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.uc46;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentProofApprovalRequests.ApproveProofRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentProofApprovalRequests.BatchApproveProofRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentProofApprovalRequests.RejectProofRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.BankDetails;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Payment;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.MatchStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OcrStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.OverpaymentHandling;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof.ProofStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashPaymentStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentProofApprovalRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentProofApprovalRepository.ApprovalInvoiceContext;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.PaymentProofRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceCashLedger;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.PaymentConfirmedEvent;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.PaymentMethodType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.PaymentProofRejectedEvent;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentProofStorageService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.PaymentProofApprovalServiceImpl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentProofApprovalServiceImplTest {

    @Mock private PaymentProofRepository proofRepository;
    @Mock private PaymentProofApprovalRepository approvalRepository;
    @Mock private CashPaymentStore cashPaymentStore;
    @Mock private FundingSourceRepository fundingSourceRepository;
    @Mock private InvoiceCashLedger invoiceCashLedger;
    @Mock private NotificationService notificationService;
    @Mock private PaymentProofStorageService storageService;
    @Mock private ProvisionalAccess access;
    @Mock private EntityManager entityManager;
    @Mock private PlatformTransactionManager transactionManager;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC);
    private PaymentProofApprovalServiceImpl service;

    private final UUID accountId = UUID.randomUUID();
    private final UUID hostId = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();
    private final UUID invoiceId = UUID.randomUUID();
    private final UUID proofId = UUID.randomUUID();
    private final UUID bankSourceId = UUID.randomUUID();
    private final UUID areaId = UUID.randomUUID();
    private final UUID buildingId = UUID.randomUUID();
    private final UUID roomId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        lenient().when(access.require(AccountRole.HOST))
                .thenReturn(new Actor(accountId, hostId, null, AccountRole.HOST));
        lenient().when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenAnswer(inv -> new SimpleTransactionStatus());

        service = new PaymentProofApprovalServiceImpl(
                proofRepository,
                approvalRepository,
                cashPaymentStore,
                fundingSourceRepository,
                invoiceCashLedger,
                notificationService,
                storageService,
                access,
                entityManager,
                transactionManager,
                clock
        );
    }

    @Test
    void approveProofMainFlowSettlesInvoiceRecordsCashLedgerAndNotifiesCustomer() {
        PaymentProof proof = pendingProof(proofId, invoiceId, 3_500_000L, MatchStatus.EXACT_MATCH);
        ApprovalInvoiceContext invoice = invoiceContext(3_500_000L, BigDecimal.ZERO, bankSourceId);
        FundingSource bankSource = activeBankSource(bankSourceId);
        UUID cashEntryId = UUID.randomUUID();
        UUID receiptId = UUID.randomUUID();

        when(proofRepository.findByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(cashPaymentStore.lockInvoice(invoiceId, hostId)).thenReturn(true);
        when(proofRepository.lockByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(approvalRepository.findInvoiceContext(invoiceId, hostId)).thenReturn(Optional.of(invoice));
        when(fundingSourceRepository.lock(hostId, bankSourceId)).thenReturn(Optional.of(bankSource));
        when(invoiceCashLedger.record(any(), any(), any(), any())).thenReturn(cashEntryId);
        when(notificationService.notifyPaymentConfirmed(any())).thenReturn(receiptId);

        var response = service.approveProof(proofId, null);

        assertEquals(ProofStatus.APPROVED, proof.getStatus());
        assertEquals(accountId, proof.getApprovedBy());
        assertEquals(clock.instant(), proof.getApprovedAt());
        assertEquals(3_500_000L, proof.getApprovedAmount());
        assertEquals(0L, proof.getOverpaymentAmount());
        assertNotNull(proof.getPaymentId());

        assertEquals(InvoicePaymentStatus.PAID, response.invoicePaymentStatus());
        assertEquals(3_500_000L, response.approvedAmount());
        assertEquals(0L, response.remainingAmount());
        assertEquals(cashEntryId, response.cashEntryId());
        assertEquals(receiptId, response.notificationReceiptId());
        assertEquals("Đã gạch nợ hóa đơn Phòng P101 thành công", response.message());

        ArgumentCaptor<Payment> paymentCaptor = ArgumentCaptor.forClass(Payment.class);
        verify(entityManager).persist(paymentCaptor.capture());
        Payment persisted = paymentCaptor.getValue();
        assertEquals("BANK_TRANSFER", persisted.getMethod());
        assertEquals("CONFIRMED", persisted.getStatus());
        assertEquals(3_500_000L, persisted.getAmount());

        ArgumentCaptor<PaymentConfirmedEvent> eventCaptor = ArgumentCaptor.forClass(PaymentConfirmedEvent.class);
        verify(notificationService).notifyPaymentConfirmed(eventCaptor.capture());
        assertEquals(PaymentMethodType.BANK_TRANSFER, eventCaptor.getValue().method());
        assertEquals(InvoicePaymentStatus.PAID, eventCaptor.getValue().paymentStatus());
    }

    @Test
    void approveProofPartialPayment3aLeavesPositiveRemainingBalance() {
        PaymentProof proof = pendingProof(proofId, invoiceId, 3_500_000L, MatchStatus.NEEDS_REVIEW);
        ApprovalInvoiceContext invoice = invoiceContext(3_500_000L, BigDecimal.ZERO, bankSourceId);
        FundingSource bankSource = activeBankSource(bankSourceId);

        when(proofRepository.findByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(cashPaymentStore.lockInvoice(invoiceId, hostId)).thenReturn(true);
        when(proofRepository.lockByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(approvalRepository.findInvoiceContext(invoiceId, hostId)).thenReturn(Optional.of(invoice));
        when(approvalRepository.countConfirmedPayments(invoiceId, hostId)).thenReturn(0L);
        when(fundingSourceRepository.lock(hostId, bankSourceId)).thenReturn(Optional.of(bankSource));
        when(invoiceCashLedger.record(any(), any(), any(), any())).thenReturn(UUID.randomUUID());

        var req = new ApproveProofRequest(BigDecimal.valueOf(2_000_000L), null, null, null);
        var response = service.approveProof(proofId, req);

        assertEquals(InvoicePaymentStatus.PARTIALLY_PAID, response.invoicePaymentStatus());
        assertEquals(2_000_000L, response.approvedAmount());
        assertEquals(2_000_000L, response.paidTotal());
        assertEquals(1_500_000L, response.remainingAmount());
        assertEquals(ProofStatus.APPROVED, proof.getStatus());
        assertEquals(2_000_000L, proof.getApprovedAmount());
    }

    @Test
    void approveProofOverpayment3bRequiresHandlingThenSettlesExactRemaining() {
        PaymentProof proof = pendingProof(proofId, invoiceId, 3_700_000L, MatchStatus.NEEDS_REVIEW);
        ApprovalInvoiceContext invoice = invoiceContext(3_500_000L, BigDecimal.ZERO, bankSourceId);
        FundingSource bankSource = activeBankSource(bankSourceId);

        when(proofRepository.findByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(cashPaymentStore.lockInvoice(invoiceId, hostId)).thenReturn(true);
        when(proofRepository.lockByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(approvalRepository.findInvoiceContext(invoiceId, hostId)).thenReturn(Optional.of(invoice));

        FundingFailure missingHandling = assertThrows(FundingFailure.class,
                () -> service.approveProof(proofId, ApproveProofRequest.empty()));
        assertEquals(HttpStatus.CONFLICT, missingHandling.getStatus());
        assertEquals("OVERPAYMENT_HANDLING_REQUIRED", missingHandling.getCode());

        when(fundingSourceRepository.lock(hostId, bankSourceId)).thenReturn(Optional.of(bankSource));
        when(invoiceCashLedger.record(any(), any(), any(), any())).thenReturn(UUID.randomUUID());

        var req = new ApproveProofRequest(
                null,
                OverpaymentHandling.CARRY_FORWARD_NEXT_PERIOD,
                "Cấn trừ 200k sang tiền điện tháng sau",
                null
        );
        var response = service.approveProof(proofId, req);

        assertEquals(InvoicePaymentStatus.PAID, response.invoicePaymentStatus());
        assertEquals(3_500_000L, response.approvedAmount());
        assertEquals(0L, response.remainingAmount());
        assertEquals(200_000L, response.overpaymentAmount());
        assertEquals(OverpaymentHandling.CARRY_FORWARD_NEXT_PERIOD, response.overpaymentHandling());
        assertEquals(200_000L, proof.getOverpaymentAmount());
        assertEquals(OverpaymentHandling.CARRY_FORWARD_NEXT_PERIOD, proof.getOverpaymentHandling());
        assertEquals("Cấn trừ 200k sang tiền điện tháng sau", proof.getOverpaymentNote());
    }

    @Test
    void batchApprove2aIsolatesFailuresAndApprovesValidExactMatchProofs() {
        UUID validId = UUID.randomUUID();
        UUID reviewId = UUID.randomUUID();
        UUID alreadyDoneId = UUID.randomUUID();
        UUID validInvoiceId = UUID.randomUUID();
        UUID reviewInvoiceId = UUID.randomUUID();
        UUID doneInvoiceId = UUID.randomUUID();

        PaymentProof validProof = pendingProof(validId, validInvoiceId, 3_000_000L, MatchStatus.EXACT_MATCH);
        PaymentProof reviewProof = pendingProof(reviewId, reviewInvoiceId, 3_000_000L, MatchStatus.NEEDS_REVIEW);
        PaymentProof doneProof = pendingProof(alreadyDoneId, doneInvoiceId, 3_000_000L, MatchStatus.EXACT_MATCH);
        doneProof.reject(accountId, clock.instant(), "Ảnh mờ");

        when(proofRepository.findByIdAndHostId(validId, hostId)).thenReturn(Optional.of(validProof));
        when(proofRepository.findByIdAndHostId(reviewId, hostId)).thenReturn(Optional.of(reviewProof));
        when(proofRepository.findByIdAndHostId(alreadyDoneId, hostId)).thenReturn(Optional.of(doneProof));

        when(cashPaymentStore.lockInvoice(any(), eq(hostId))).thenReturn(true);
        when(proofRepository.lockByIdAndHostId(validId, hostId)).thenReturn(Optional.of(validProof));
        when(proofRepository.lockByIdAndHostId(reviewId, hostId)).thenReturn(Optional.of(reviewProof));
        when(proofRepository.lockByIdAndHostId(alreadyDoneId, hostId)).thenReturn(Optional.of(doneProof));

        when(approvalRepository.findInvoiceContext(validInvoiceId, hostId))
                .thenReturn(Optional.of(invoiceContext(3_000_000L, BigDecimal.ZERO, bankSourceId)));
        when(fundingSourceRepository.lock(hostId, bankSourceId))
                .thenReturn(Optional.of(activeBankSource(bankSourceId)));
        when(invoiceCashLedger.record(any(), any(), any(), any())).thenReturn(UUID.randomUUID());

        var result = service.batchApproveProofs(new BatchApproveProofRequest(List.of(validId, reviewId, alreadyDoneId)));

        assertEquals(3, result.totalRequested());
        assertEquals(1, result.succeededCount());
        assertEquals(2, result.failedCount());
        assertTrue(result.results().get(0).success());
        assertEquals("BATCH_REQUIRES_EXACT_MATCH", result.results().get(1).errorCode());
        assertEquals("PROOF_ALREADY_PROCESSED", result.results().get(2).errorCode());
    }

    @Test
    void rejectProof3cUpdatesStatusAndNotifiesCustomerWithReason() {
        PaymentProof proof = pendingProof(proofId, invoiceId, 3_500_000L, MatchStatus.NEEDS_REVIEW);
        ApprovalInvoiceContext invoice = invoiceContext(3_500_000L, BigDecimal.ZERO, bankSourceId);
        UUID receiptId = UUID.randomUUID();

        when(proofRepository.lockByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(approvalRepository.findInvoiceContext(invoiceId, hostId)).thenReturn(Optional.of(invoice));
        when(notificationService.notifyPaymentProofRejected(any())).thenReturn(receiptId);

        var response = service.rejectProof(proofId, new RejectProofRequest("Chưa nhận được tiền trong tài khoản"));

        assertEquals(ProofStatus.REJECTED, proof.getStatus());
        assertEquals(accountId, proof.getRejectedBy());
        assertEquals("Chưa nhận được tiền trong tài khoản", proof.getRejectionReason());
        assertEquals(receiptId, response.notificationReceiptId());
        verify(entityManager, never()).persist(any());
        verify(invoiceCashLedger, never()).record(any(), any(), any(), any());

        ArgumentCaptor<PaymentProofRejectedEvent> eventCaptor = ArgumentCaptor.forClass(PaymentProofRejectedEvent.class);
        verify(notificationService).notifyPaymentProofRejected(eventCaptor.capture());
        assertEquals("Chưa nhận được tiền trong tài khoản", eventCaptor.getValue().reason());
    }

    @Test
    void approveAlreadyProcessedProof5aThrowsConflict() {
        PaymentProof proof = pendingProof(proofId, invoiceId, 3_500_000L, MatchStatus.EXACT_MATCH);
        proof.approve(accountId, clock.instant(), 3_500_000L, UUID.randomUUID(), 0L, null, null);

        when(proofRepository.findByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(cashPaymentStore.lockInvoice(invoiceId, hostId)).thenReturn(true);
        when(proofRepository.lockByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));

        FundingFailure ex = assertThrows(FundingFailure.class,
                () -> service.approveProof(proofId, ApproveProofRequest.empty()));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("PROOF_ALREADY_PROCESSED", ex.getCode());
        assertEquals("Biên lai này đã được xử lý trước đó", ex.getMessage());
    }

    @Test
    void approveAlreadySettledInvoice5bThrowsConflict() {
        PaymentProof proof = pendingProof(proofId, invoiceId, 3_500_000L, MatchStatus.EXACT_MATCH);
        ApprovalInvoiceContext settledInvoice = invoiceContext(3_500_000L, BigDecimal.valueOf(3_500_000L), bankSourceId);

        when(proofRepository.findByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(cashPaymentStore.lockInvoice(invoiceId, hostId)).thenReturn(true);
        when(proofRepository.lockByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(approvalRepository.findInvoiceContext(invoiceId, hostId)).thenReturn(Optional.of(settledInvoice));

        FundingFailure ex = assertThrows(FundingFailure.class,
                () -> service.approveProof(proofId, ApproveProofRequest.empty()));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("INVOICE_ALREADY_SETTLED", ex.getCode());
        assertEquals("Hóa đơn này đã được tất toán trước đó. Vui lòng kiểm tra lại để tránh thu trùng tiền của khách",
                ex.getMessage());
    }

    @Test
    void approveFailure8aPropagatesExceptionWithoutApprovingProof() {
        PaymentProof proof = pendingProof(proofId, invoiceId, 3_500_000L, MatchStatus.EXACT_MATCH);
        ApprovalInvoiceContext invoice = invoiceContext(3_500_000L, BigDecimal.ZERO, bankSourceId);
        FundingSource bankSource = activeBankSource(bankSourceId);

        when(proofRepository.findByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(cashPaymentStore.lockInvoice(invoiceId, hostId)).thenReturn(true);
        when(proofRepository.lockByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(approvalRepository.findInvoiceContext(invoiceId, hostId)).thenReturn(Optional.of(invoice));
        when(fundingSourceRepository.lock(hostId, bankSourceId)).thenReturn(Optional.of(bankSource));
        when(invoiceCashLedger.record(any(), any(), any(), any())).thenThrow(new IllegalStateException("DB write error"));

        assertThrows(IllegalStateException.class, () -> service.approveProof(proofId, ApproveProofRequest.empty()));
        assertEquals(ProofStatus.PENDING_HOST_APPROVAL, proof.getStatus());
        verify(proofRepository, never()).saveAndFlush(any());
        verify(notificationService, never()).notifyPaymentConfirmed(any());
    }

    @Test
    void idorAccessToAnotherHostProofThrowsForbidden() {
        when(proofRepository.findByIdAndHostId(proofId, hostId)).thenReturn(Optional.empty());
        when(proofRepository.existsByIdAndHostIdNot(proofId, hostId)).thenReturn(true);

        FundingFailure ex = assertThrows(FundingFailure.class, () -> service.getProofComparisonCard(proofId));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("PROOF_ACCESS_DENIED", ex.getCode());
    }

    @Test
    void getProofComparisonCardReturnsPresignedUrlAndOverpaymentWarning() {
        PaymentProof proof = pendingProof(proofId, invoiceId, 3_600_000L, MatchStatus.NEEDS_REVIEW);
        ApprovalInvoiceContext invoice = invoiceContext(3_500_000L, BigDecimal.ZERO, bankSourceId);

        when(proofRepository.findByIdAndHostId(proofId, hostId)).thenReturn(Optional.of(proof));
        when(approvalRepository.findInvoiceContext(invoiceId, hostId)).thenReturn(Optional.of(invoice));
        when(storageService.presign(proof.getStorageKey())).thenReturn("https://signed.example/proof.png");
        when(fundingSourceRepository.list(hostId, FundingType.BANK, true))
                .thenReturn(List.of(activeBankSource(bankSourceId)));

        var card = service.getProofComparisonCard(proofId);

        assertEquals("https://signed.example/proof.png", card.receiptImageUrl());
        assertTrue(card.overpaymentDetected());
        assertEquals(100_000L, card.overpaymentAmount());
        assertEquals(bankSourceId, card.defaultBankSourceId());
        assertEquals(1, card.availableBankSources().size());
    }

    private PaymentProof pendingProof(UUID id, UUID invId, long amount, MatchStatus matchStatus) {
        return PaymentProof.submit(
                id,
                invId,
                hostId,
                customerId,
                amount,
                "payment-proofs/" + id + ".png",
                "hash-" + id,
                "FT2612040001",
                OcrStatus.SUCCESS,
                amount,
                "1234567890",
                "THANH TOAN P101",
                "raw text",
                matchStatus,
                false,
                null,
                clock.instant()
        );
    }

    private FundingSource activeBankSource(UUID id) {
        return FundingSource.create(
                id,
                mock(Host.class),
                "Vietcombank Chủ Trọ",
                FundingType.BANK,
                new BankDetails("VCB", "1234567890", "NGUYEN VAN A")
        );
    }

    private ApprovalInvoiceContext invoiceContext(long total, BigDecimal paid, UUID defaultBankId) {
        return new ApprovalInvoiceContext() {
            @Override public String getLifecycle() { return "ISSUED"; }
            @Override public String getNumber() { return "INV-202612-001"; }
            @Override public LocalDate getDueDate() { return LocalDate.of(2026, 12, 10); }
            @Override public UUID getRoomId() { return roomId; }
            @Override public String getRoomCode() { return "P101"; }
            @Override public UUID getBuildingId() { return buildingId; }
            @Override public String getBuildingName() { return "Tòa A"; }
            @Override public UUID getAreaId() { return areaId; }
            @Override public UUID getCustomerId() { return customerId; }
            @Override public String getCustomerName() { return "Trần Văn Khách"; }
            @Override public Long getTotal() { return total; }
            @Override public BigDecimal getPaid() { return paid; }
            @Override public Boolean getAllowTransfer() { return true; }
            @Override public UUID getBankDefaultId() { return defaultBankId; }
        };
    }
}
