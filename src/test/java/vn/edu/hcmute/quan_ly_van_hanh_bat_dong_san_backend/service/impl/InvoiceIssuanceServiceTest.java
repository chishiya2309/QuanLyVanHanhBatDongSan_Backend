package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.InvoiceIssuanceFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.BankDetails;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Host;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomPaymentPolicy;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.SupportedBank;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingPolicyRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceIssuanceRequestRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceNotificationOutboxRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository.IssuanceContext;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository.ScopeView;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.SupportedBankRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService.Calculation;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService.Issue;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService.Review;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService.Status;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService.ConfirmedPaymentMode;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService.IssueCommand;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.Channel;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.ChannelAdapter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.DeliveryPayload;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class InvoiceIssuanceServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-15T08:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 15);
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("Asia/Ho_Chi_Minh"));

    private InvoiceRepository invoiceRepository;
    private InvoiceIssuanceRequestRepository requestRepository;
    private InvoiceNotificationOutboxRepository outboxRepository;
    private FundingPolicyRepository policyRepository;
    private FundingSourceRepository fundingSourceRepository;
    private SupportedBankRepository supportedBankRepository;
    private ProvisionalAccess access;
    private InvoiceDraftService drafts;
    private ApplicationEventPublisher events;
    private InvoiceIssuanceServiceImpl service;

    private UUID hostId, hostAccountId, invoiceId, periodId, roomId, contractId, customerId, tenancyId;
    private Actor hostActor;

    @BeforeEach
    void setUp() {
        invoiceRepository = mock(InvoiceRepository.class);
        requestRepository = mock(InvoiceIssuanceRequestRepository.class);
        outboxRepository = mock(InvoiceNotificationOutboxRepository.class);
        policyRepository = mock(FundingPolicyRepository.class);
        fundingSourceRepository = mock(FundingSourceRepository.class);
        supportedBankRepository = mock(SupportedBankRepository.class);
        access = mock(ProvisionalAccess.class);
        drafts = mock(InvoiceDraftService.class);
        events = mock(ApplicationEventPublisher.class);

        PlatformTransactionManager txManager = new PlatformTransactionManager() {
            @Override public TransactionStatus getTransaction(TransactionDefinition definition) {
                return new SimpleTransactionStatus();
            }
            @Override public void commit(TransactionStatus status) {}
            @Override public void rollback(TransactionStatus status) {}
        };

        service = new InvoiceIssuanceServiceImpl(
            invoiceRepository, requestRepository, outboxRepository, policyRepository,
            fundingSourceRepository, supportedBankRepository, access, drafts,
            events, new ObjectMapper(), CLOCK, txManager
        );

        hostId = UUID.randomUUID();
        hostAccountId = UUID.randomUUID();
        invoiceId = UUID.randomUUID();
        periodId = UUID.randomUUID();
        roomId = UUID.randomUUID();
        contractId = UUID.randomUUID();
        customerId = UUID.randomUUID();
        tenancyId = UUID.randomUUID();
        hostActor = new Actor(hostAccountId, hostId, null, AccountRole.HOST);

        when(access.require(AccountRole.HOST)).thenReturn(hostActor);
        when(access.today()).thenReturn(TODAY);
    }

    @Test
    void crossHostAccessReturnsForbiddenWithoutLeakingDetails() {
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.empty());
        var otherScope = mock(ScopeView.class);
        when(otherScope.getHostId()).thenReturn(UUID.randomUUID());
        when(invoiceRepository.findScopeView(invoiceId)).thenReturn(Optional.of(otherScope));

        var ex = assertThrows(InvoiceIssuanceFailure.class, () -> service.getIssuanceReview(invoiceId));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertEquals("INVOICE_ACCESS_DENIED", ex.getCode());
    }

    @Test
    void emptyLinesRejectedAndNotConfusedWithZeroTotalInvoice() {
        var ctx = baseDraftContext("ACTIVE", LocalDate.of(2026, 11, 20));
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));
        when(invoiceRepository.lockRoomForIssuance(roomId, hostId)).thenReturn(Optional.of(roomId));
        when(invoiceRepository.lockPeriodForIssuance(periodId, hostId)).thenReturn(Optional.of(periodId));

        var emptyCalc = new Calculation(Status.COMPLETE, 0L, null, List.of(), List.of(), "fp1", Map.of(), List.of());
        when(drafts.review(invoiceId)).thenReturn(new Review(1L, LocalDate.of(2026, 11, 20), false, false, true, null, List.of(), emptyCalc));

        var ex = assertThrows(InvoiceIssuanceFailure.class, () -> service.issue(invoiceId, LocalDate.of(2026, 11, 20), false));
        assertEquals("INVOICE_NO_LINES", ex.getCode());
    }

    @Test
    void pastDueWithVersionRequiresReasonAndSucceedsWhenConfirmedWithReason() {
        LocalDate pastDue = LocalDate.of(2026, 11, 10);
        var ctx = baseDraftContext("TERMINATED", pastDue);
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));
        when(invoiceRepository.lockRoomForIssuance(roomId, hostId)).thenReturn(Optional.of(roomId));
        when(invoiceRepository.lockPeriodForIssuance(periodId, hostId)).thenReturn(Optional.of(periodId));
        when(drafts.review(invoiceId)).thenReturn(validZeroTotalReview(pastDue));

        var missingReason = assertThrows(InvoiceIssuanceFailure.class, () ->
            service.issue(invoiceId, new IssueCommand(pastDue, true, 1L, "fp1", "  ", false, null, null)));
        assertEquals("INVOICE_PAST_DUE_REASON_REQUIRED", missingReason.getCode());

        when(invoiceRepository.issueInvoiceWithMetadata(eq(invoiceId), anyString(), eq(pastDue), anyString(),
            anyString(), eq(NOW), eq(hostAccountId), eq("Khách đã hẹn đóng"), eq("POLICY_DEFAULT"))).thenReturn(1);
        when(invoiceRepository.sealOpenPeriod(periodId)).thenReturn(1);

        var result = service.issue(invoiceId,
            new IssueCommand(pastDue, true, 1L, "fp1", "Khách đã hẹn đóng", false, null, null));
        assertEquals("ISSUED", result.lifecycle());
        assertEquals(0L, result.total());
        assertEquals(0L, result.remaining());
        assertEquals(InvoicePaymentStatus.PAID, result.paymentStatus());
        assertFalse(result.notificationRequested());
        verify(outboxRepository, never()).enqueueIfAbsent(any(), any(), any(), any(), any(), any(), anyInt(), any());
    }

    @Test
    void dualMethodWithBrokenBankWarnsAndAllowsCashOnlyOverride() {
        LocalDate due = LocalDate.of(2026, 11, 25);
        var ctx = baseDraftContext("ACTIVE", due);
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));
        when(invoiceRepository.lockRoomForIssuance(roomId, hostId)).thenReturn(Optional.of(roomId));
        when(invoiceRepository.lockPeriodForIssuance(periodId, hostId)).thenReturn(Optional.of(periodId));
        when(drafts.review(invoiceId)).thenReturn(validReview(due, 1_500_000L));

        Host hostEntity = mock(Host.class);
        when(hostEntity.getId()).thenReturn(hostId);
        UUID cashId = UUID.randomUUID();
        UUID bankId = UUID.randomUUID();
        var cashSource = FundingSource.create(cashId, hostEntity, "Quỹ tiền mặt", FundingType.CASH, null);
        var bankSource = FundingSource.create(bankId, hostEntity, "VCB", FundingType.BANK,
            new BankDetails("VCB", "0123456789", "NGUYEN VAN A"));
        bankSource.changeStatus(false); // Inactive bank!

        var policy = RoomPaymentPolicy.create(roomId, hostId);
        policy.configure(true, true, cashSource, bankSource);

        when(policyRepository.findById(roomId)).thenReturn(Optional.of(policy));
        when(fundingSourceRepository.findByIdAndHostId(cashId, hostId)).thenReturn(Optional.of(cashSource));
        when(fundingSourceRepository.findByIdAndHostId(bankId, hostId)).thenReturn(Optional.of(bankSource));
        when(fundingSourceRepository.lock(hostId, cashId)).thenReturn(Optional.of(cashSource));
        when(fundingSourceRepository.lock(hostId, bankId)).thenReturn(Optional.of(bankSource));

        var review = service.getIssuanceReview(invoiceId);
        assertTrue(review.canIssue());
        assertTrue(review.transferUnavailable());
        assertTrue(review.canConfirmCashOnly());
        assertTrue(review.requiresConfirmation());

        // Without CASH_ONLY_OVERRIDE -> blocked with INVOICE_TRANSFER_UNAVAILABLE_CONFIRM_CASH
        var blocked = assertThrows(InvoiceIssuanceFailure.class, () ->
            service.issue(invoiceId, new IssueCommand(due, false, 1L, "fp1", null, false, null, null)));
        assertEquals("INVOICE_TRANSFER_UNAVAILABLE_CONFIRM_CASH", blocked.getCode());

        // With CASH_ONLY_OVERRIDE -> succeeds without changing room_payment_policies
        when(invoiceRepository.issueInvoiceWithMetadata(eq(invoiceId), anyString(), eq(due), anyString(),
            anyString(), eq(NOW), eq(hostAccountId), isNull(), eq("CASH_ONLY_OVERRIDE"))).thenReturn(1);
        when(invoiceRepository.sealOpenPeriod(periodId)).thenReturn(1);

        var issued = service.issue(invoiceId,
            new IssueCommand(due, false, 1L, "fp1", null, false, ConfirmedPaymentMode.CASH_ONLY_OVERRIDE, null));
        assertEquals(ConfirmedPaymentMode.CASH_ONLY_OVERRIDE, issued.confirmedPaymentMode());
        assertEquals(InvoicePaymentStatus.UNPAID, issued.paymentStatus());
        assertEquals(1_500_000L, issued.remaining());
        verify(policyRepository, never()).save(any());
    }

    @Test
    void collisionOnPaymentReferenceRetriesUpToLimit() {
        LocalDate due = LocalDate.of(2026, 11, 25);
        var ctx = baseDraftContext("ACTIVE", due);
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));
        when(invoiceRepository.lockRoomForIssuance(roomId, hostId)).thenReturn(Optional.of(roomId));
        when(invoiceRepository.lockPeriodForIssuance(periodId, hostId)).thenReturn(Optional.of(periodId));
        when(drafts.review(invoiceId)).thenReturn(validZeroTotalReview(due));

        AtomicInteger calls = new AtomicInteger();
        when(invoiceRepository.issueInvoiceWithMetadata(eq(invoiceId), anyString(), eq(due), anyString(),
            anyString(), eq(NOW), eq(hostAccountId), isNull(), eq("POLICY_DEFAULT"))).thenAnswer(inv -> {
                if (calls.incrementAndGet() <= 2) {
                    throw new DataIntegrityViolationException("duplicate key value violates unique constraint \"invoices_payment_reference_key\"");
                }
                return 1;
            });
        when(invoiceRepository.sealOpenPeriod(periodId)).thenReturn(1);

        var result = service.issue(invoiceId, new IssueCommand(due, false, 1L, "fp1", null, false, null, null));
        assertEquals(3, calls.get());
        assertEquals("ISSUED", result.lifecycle());
    }

    @Test
    void outboxPartialFailureRetriesOnlyFailedChannel() {
        UUID outboxId = UUID.randomUUID();
        var outbox = InvoiceNotificationOutbox.newInvoice(invoiceId, hostId, customerId, Map.of("invoiceNumber", "HD1"), NOW);
        org.springframework.test.util.ReflectionTestUtils.setField(outbox, "id", outboxId);
        InvoiceNotificationOutboxRepository repo = mock(InvoiceNotificationOutboxRepository.class);
        when(repo.findSingleForClaim(eq(outboxId), any())).thenReturn(Optional.of(outbox));
        when(repo.findById(outboxId)).thenReturn(Optional.of(outbox));

        var channels = mock(InvoiceNotificationOutboxRepository.CustomerChannels.class);
        when(channels.getAccountId()).thenReturn(UUID.randomUUID());
        when(channels.getEmail()).thenReturn("tenant@example.com");
        when(channels.getFullName()).thenReturn("Nguyen Van B");
        when(repo.findCustomerChannels(customerId)).thenReturn(Optional.of(channels));

        AtomicInteger inAppCalls = new AtomicInteger();
        AtomicInteger emailCalls = new AtomicInteger();
        ChannelAdapter inApp = new ChannelAdapter() {
            @Override public Channel channel() { return Channel.IN_APP; }
            @Override public void send(DeliveryPayload payload) { inAppCalls.incrementAndGet(); }
        };
        ChannelAdapter email = new ChannelAdapter() {
            @Override public Channel channel() { return Channel.EMAIL; }
            @Override public void send(DeliveryPayload payload) {
                if (emailCalls.incrementAndGet() == 1) throw new RuntimeException("SMTP timeout");
            }
        };

        @SuppressWarnings("unchecked")
        ObjectProvider<ChannelAdapter> provider = mock(ObjectProvider.class);
        when(provider.stream()).thenAnswer(inv -> Stream.of(inApp, email));

        PlatformTransactionManager txManager = new PlatformTransactionManager() {
            @Override public TransactionStatus getTransaction(TransactionDefinition definition) {
                return new SimpleTransactionStatus();
            }
            @Override public void commit(TransactionStatus status) {}
            @Override public void rollback(TransactionStatus status) {}
        };
        var worker = new InvoiceNotificationOutboxWorker(repo, provider, txManager, CLOCK);

        worker.dispatch(outboxId);
        assertEquals(InvoiceNotificationOutbox.Status.PARTIAL_FAILED, outbox.getStatus());
        assertEquals("SUCCEEDED", outbox.getChannelStates().get("IN_APP"));
        assertEquals("FAILED", outbox.getChannelStates().get("EMAIL"));
        assertEquals(1, inAppCalls.get());
        assertEquals(1, emailCalls.get());

        // Second attempt must NOT re-send IN_APP, only retry EMAIL!
        worker.dispatch(outboxId);
        assertEquals(InvoiceNotificationOutbox.Status.SUCCEEDED, outbox.getStatus());
        assertEquals("SUCCEEDED", outbox.getChannelStates().get("EMAIL"));
        assertEquals(1, inAppCalls.get());
        assertEquals(2, emailCalls.get());
    }

    private Review validZeroTotalReview(LocalDate due) {
        return validReview(due, 0L);
    }

    private Review validReview(LocalDate due, long total) {
        var line = new InvoiceDraftService.Line("rent",
            new InvoiceIssuanceService.Line("Tiền thuê", BigDecimal.ONE, BigDecimal.valueOf(total), total, Map.of()));
        var calc = new Calculation(Status.COMPLETE, total, null, List.of(line), List.of(), "fp1", Map.of("rent", "v1"), List.of());
        return new Review(1L, due, false, false, true, null, List.of(), calc);
    }

    private IssuanceContext baseDraftContext(String rentalStatus, LocalDate dueDate) {
        return new IssuanceContext() {
            @Override public UUID getInvoiceId() { return invoiceId; }
            @Override public UUID getPeriodId() { return periodId; }
            @Override public String getLifecycle() { return "DRAFT"; }
            @Override public Long getInvoiceVersion() { return 1L; }
            @Override public String getInvoiceNumber() { return "HD" + invoiceId.toString().replace("-", "").toUpperCase(); }
            @Override public LocalDate getDueDate() { return dueDate; }
            @Override public Instant getIssuedAt() { return null; }
            @Override public UUID getIssuedBy() { return null; }
            @Override public Boolean getDraftPastDueConfirmed() { return false; }
            @Override public String getPastDueReason() { return null; }
            @Override public String getConfirmedPaymentMode() { return null; }
            @Override public String getPaymentReference() { return null; }
            @Override public String getIssuedSnapshot() { return null; }
            @Override public String getDraftCalculation() { return "{}"; }
            @Override public String getPeriodStatus() { return "OPEN"; }
            @Override public LocalDate getFromDate() { return LocalDate.of(2026, 11, 1); }
            @Override public LocalDate getToDate() { return LocalDate.of(2026, 12, 1); }
            @Override public LocalDate getCycleStart() { return LocalDate.of(2026, 11, 1); }
            @Override public LocalDate getCycleEnd() { return LocalDate.of(2026, 12, 1); }
            @Override public UUID getTenancyId() { return tenancyId; }
            @Override public LocalDate getTenancyFrom() { return LocalDate.of(2026, 1, 1); }
            @Override public LocalDate getTenancyTo() { return null; }
            @Override public BigDecimal getTenancyRent() { return BigDecimal.valueOf(1_500_000); }
            @Override public UUID getContractId() { return contractId; }
            @Override public String getContractNumber() { return "HDT-001"; }
            @Override public String getRentalStatus() { return rentalStatus; }
            @Override public LocalDate getContractStartDate() { return LocalDate.of(2026, 1, 1); }
            @Override public LocalDate getContractEndDate() { return LocalDate.of(2027, 1, 1); }
            @Override public Integer getPaymentTermDays() { return 7; }
            @Override public UUID getHostId() { return hostId; }
            @Override public String getHostBusinessName() { return "Nhà trọ Demo"; }
            @Override public String getHostBusinessEmail() { return "host@example.com"; }
            @Override public String getHostBusinessPhone() { return "+84901234567"; }
            @Override public UUID getRoomHostId() { return hostId; }
            @Override public UUID getCustomerHostId() { return hostId; }
            @Override public UUID getRoomId() { return roomId; }
            @Override public String getRoomCode() { return "P101"; }
            @Override public String getRoomName() { return "Phòng 101"; }
            @Override public UUID getBuildingId() { return UUID.randomUUID(); }
            @Override public String getBuildingName() { return "Tòa A"; }
            @Override public String getBuildingAddress() { return "123 Đường ABC"; }
            @Override public UUID getCustomerId() { return customerId; }
            @Override public String getCustomerFullName() { return "Nguyễn Văn B"; }
            @Override public String getCustomerPhone() { return "+84909999999"; }
            @Override public String getCustomerEmail() { return "tenant@example.com"; }
            @Override public UUID getCustomerAccountId() { return UUID.randomUUID(); }
        };
    }
}
