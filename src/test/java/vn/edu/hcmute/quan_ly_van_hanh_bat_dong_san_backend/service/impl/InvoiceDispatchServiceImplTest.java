package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceDispatchRequests.BatchSendInvoiceRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceDispatchRequests.BatchSendPreviewRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceDispatchRequests.SendInvoiceRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.InvoiceDispatchException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceDispatchLogRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceDispatchLogRepository.AccountDisplayNameRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceDispatchLogRepository.CustomerActiveChannelRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceNotificationOutboxRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceQueryRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository.IssuanceContext;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDispatchService.InvoiceDispatchQueuedEvent;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PublicPaymentLinkService;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceDispatchServiceImplTest {

    @Mock private ProvisionalAccess access;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private InvoiceQueryRepository invoiceQueryRepository;
    @Mock private InvoiceDispatchLogRepository dispatchLogRepository;
    @Mock private InvoiceNotificationOutboxRepository outboxRepository;
    @Mock private HostNotificationSettingsRepository hostSettingsRepository;
    @Mock private PublicPaymentLinkService publicPaymentLinkService;
    @Mock private ApplicationEventPublisher events;
    @Mock private AuthProperties authProperties;
    @Mock private PlatformTransactionManager transactionManager;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Instant now = Instant.parse("2026-12-06T04:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);

    private UUID hostId;
    private UUID accountId;
    private UUID invoiceId;
    private UUID customerId;
    private UUID customerAccountId;
    private ProvisionalAccess.Actor hostActor;
    private InvoiceDispatchServiceImpl service;

    @BeforeEach
    void setUp() {
        hostId = UUID.randomUUID();
        accountId = UUID.randomUUID();
        invoiceId = UUID.randomUUID();
        customerId = UUID.randomUUID();
        customerAccountId = UUID.randomUUID();
        hostActor = new ProvisionalAccess.Actor(accountId, hostId, null, AccountRole.HOST);

        lenient().when(access.require(AccountRole.HOST)).thenReturn(hostActor);
        lenient().when(transactionManager.getTransaction(any(TransactionDefinition.class)))
            .thenReturn(new SimpleTransactionStatus());
        lenient().when(authProperties.frontendOrigin()).thenReturn("http://localhost:5173");
        lenient().when(hostSettingsRepository.getOrDefault(hostId))
            .thenReturn(HostNotificationSettings.defaults(hostId));
        lenient().when(dispatchLogRepository.findLatestCreatedAtByInvoiceId(any()))
            .thenReturn(Optional.empty());
        lenient().when(outboxRepository.findLatestCreatedAtByInvoiceId(any()))
            .thenReturn(Optional.empty());

        service = new InvoiceDispatchServiceImpl(
            access,
            invoiceRepository,
            invoiceQueryRepository,
            dispatchLogRepository,
            outboxRepository,
            hostSettingsRepository,
            publicPaymentLinkService,
            events,
            authProperties,
            objectMapper,
            clock,
            transactionManager,
            4
        );
    }

    @Test
    void getSendPreview_shouldReturnImmutableSnapshotAndAvailableChannels() {
        IssuanceContext ctx = mockIssuedContext(invoiceId, "ISSUED", 3_500_000L);
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));
        when(invoiceRepository.sumConfirmedPayments(invoiceId, hostId)).thenReturn(1_000_000L);
        when(dispatchLogRepository.findCustomerActiveChannels(customerId))
            .thenReturn(Optional.of(mockChannels(customerId, customerAccountId, "ACTIVE", "khach@example.com", "Nguyen Van A", "0901234567")));

        var preview = service.getSendPreview(invoiceId);

        assertThat(preview.invoiceNumber()).isEqualTo("INV-2026-001");
        assertThat(preview.totalAmount()).isEqualTo(3_500_000L);
        assertThat(preview.paidAmount()).isEqualTo(1_000_000L);
        assertThat(preview.remainingAmount()).isEqualTo(2_500_000L);
        assertThat(preview.channels().inApp().available()).isTrue();
        assertThat(preview.channels().email().available()).isTrue();
        assertThat(preview.paidResendWarningRequired()).isFalse();
        assertThat(preview.cooldownActive()).isFalse();
        assertThat(preview.maxCustomMessageLength()).isEqualTo(500);
    }

    @Test
    void sendInvoice_shouldSanitizeXssSaveOutboxAndPublishEvent() {
        IssuanceContext ctx = mockIssuedContext(invoiceId, "ISSUED", 3_500_000L);
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));
        when(invoiceRepository.sumConfirmedPayments(invoiceId, hostId)).thenReturn(0L);
        when(dispatchLogRepository.findCustomerActiveChannels(customerId))
            .thenReturn(Optional.of(mockChannels(customerId, customerAccountId, "ACTIVE", "khach@example.com", "Nguyen Van A", "0901234567")));
        when(dispatchLogRepository.save(any(InvoiceDispatchLog.class))).thenAnswer(inv -> inv.getArgument(0));

        var req = new SendInvoiceRequest(
            List.of("IN_APP", "EMAIL"),
            "<script>alert(1)</script>Nhờ bạn thanh toán đúng hạn giúp mình nhé",
            false
        );

        var response = service.sendInvoice(invoiceId, req);

        assertThat(response.status()).isEqualTo("PENDING");
        assertThat(response.selectedChannels()).containsExactly("IN_APP", "EMAIL");

        ArgumentCaptor<InvoiceDispatchLog> savedCaptor = ArgumentCaptor.forClass(InvoiceDispatchLog.class);
        verify(dispatchLogRepository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getCustomMessage())
            .isEqualTo("Nhờ bạn thanh toán đúng hạn giúp mình nhé");
        assertThat(savedCaptor.getValue().getSentBy()).isEqualTo(accountId);
        verify(events).publishEvent(new InvoiceDispatchQueuedEvent(savedCaptor.getValue().getId()));
    }

    @Test
    void sendInvoice_whenSingleChannelSelected_shouldOnlyQueueSelectedChannel() {
        IssuanceContext ctx = mockIssuedContext(invoiceId, "ISSUED", 2_000_000L);
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));
        when(invoiceRepository.sumConfirmedPayments(invoiceId, hostId)).thenReturn(0L);
        when(dispatchLogRepository.findCustomerActiveChannels(customerId))
            .thenReturn(Optional.of(mockChannels(customerId, customerAccountId, "ACTIVE", "khach@example.com", "Nguyen Van A", "0901234567")));
        when(dispatchLogRepository.save(any(InvoiceDispatchLog.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = service.sendInvoice(invoiceId, new SendInvoiceRequest(List.of("IN_APP"), null, false));

        assertThat(response.selectedChannels()).containsExactly("IN_APP");
    }

    @Test
    void sendInvoice_whenPaidAndNotConfirmed_shouldThrow409Warning3b() {
        IssuanceContext ctx = mockIssuedContext(invoiceId, "ISSUED", 2_000_000L);
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));
        when(invoiceRepository.sumConfirmedPayments(invoiceId, hostId)).thenReturn(2_000_000L);
        when(dispatchLogRepository.findCustomerActiveChannels(customerId))
            .thenReturn(Optional.of(mockChannels(customerId, customerAccountId, "ACTIVE", "khach@example.com", "Nguyen Van A", "0901234567")));

        assertThatThrownBy(() -> service.sendInvoice(invoiceId, new SendInvoiceRequest(List.of("IN_APP"), null, false)))
            .isInstanceOf(InvoiceDispatchException.class)
            .satisfies(ex -> {
                var de = (InvoiceDispatchException) ex;
                assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                assertThat(de.getCode()).isEqualTo("PAID_INVOICE_RESEND_CONFIRMATION_REQUIRED");
            });
    }

    @Test
    void sendInvoice_whenPaidAndConfirmed_shouldQueueWithPaidResendTrue() {
        IssuanceContext ctx = mockIssuedContext(invoiceId, "ISSUED", 2_000_000L);
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));
        when(invoiceRepository.sumConfirmedPayments(invoiceId, hostId)).thenReturn(2_000_000L);
        when(dispatchLogRepository.findCustomerActiveChannels(customerId))
            .thenReturn(Optional.of(mockChannels(customerId, customerAccountId, "ACTIVE", "khach@example.com", "Nguyen Van A", "0901234567")));
        when(dispatchLogRepository.save(any(InvoiceDispatchLog.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = service.sendInvoice(invoiceId, new SendInvoiceRequest(List.of("EMAIL"), null, true));

        assertThat(response.paidResend()).isTrue();
    }

    @Test
    void sendInvoice_whenDraft_shouldThrow409E2a() {
        IssuanceContext ctx = mockIssuedContext(invoiceId, "DRAFT", 2_000_000L);
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));

        assertThatThrownBy(() -> service.sendInvoice(invoiceId, new SendInvoiceRequest(List.of("IN_APP"), null, false)))
            .isInstanceOf(InvoiceDispatchException.class)
            .satisfies(ex -> {
                var de = (InvoiceDispatchException) ex;
                assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                assertThat(de.getCode()).isEqualTo("INVOICE_NOT_ISSUED");
            });
    }

    @Test
    void sendInvoice_whenNoActiveAccountAndNoEmail_shouldThrow400E2b() {
        IssuanceContext ctx = mockIssuedContext(invoiceId, "ISSUED", 2_000_000L);
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));
        when(dispatchLogRepository.findCustomerActiveChannels(customerId))
            .thenReturn(Optional.of(mockChannels(customerId, customerAccountId, "LOCKED", "invalid-email", "Nguyen Van A", "0901234567")));

        assertThatThrownBy(() -> service.sendInvoice(invoiceId, new SendInvoiceRequest(List.of("IN_APP"), null, false)))
            .isInstanceOf(InvoiceDispatchException.class)
            .satisfies(ex -> {
                var de = (InvoiceDispatchException) ex;
                assertThat(de.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(de.getCode()).isEqualTo("NOTIFICATION_NO_CONTACT_DESTINATION");
            });
    }

    @Test
    void sendInvoice_whenWithin30SecondsOfUc50Outbox_shouldThrow429E4a() {
        IssuanceContext ctx = mockIssuedContext(invoiceId, "ISSUED", 2_000_000L);
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));
        when(dispatchLogRepository.findCustomerActiveChannels(customerId))
            .thenReturn(Optional.of(mockChannels(customerId, customerAccountId, "ACTIVE", "khach@example.com", "Nguyen Van A", "0901234567")));
        when(outboxRepository.findLatestCreatedAtByInvoiceId(invoiceId))
            .thenReturn(Optional.of(now.minusSeconds(12)));

        assertThatThrownBy(() -> service.sendInvoice(invoiceId, new SendInvoiceRequest(List.of("IN_APP"), null, false)))
            .isInstanceOf(InvoiceDispatchException.class)
            .satisfies(ex -> {
                var de = (InvoiceDispatchException) ex;
                assertThat(de.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                assertThat(de.getCode()).isEqualTo("INVOICE_SEND_RATE_LIMITED");
            });
    }

    @Test
    void sendInvoice_whenBelongsToAnotherHost_shouldAuditAndThrow403E1a() {
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.empty());
        when(invoiceRepository.existsById(invoiceId)).thenReturn(true);

        assertThatThrownBy(() -> service.sendInvoice(invoiceId, new SendInvoiceRequest(List.of("IN_APP"), null, false)))
            .isInstanceOf(InvoiceDispatchException.class)
            .satisfies(ex -> {
                var de = (InvoiceDispatchException) ex;
                assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                assertThat(de.getCode()).isEqualTo("FORBIDDEN");
            });

        verify(invoiceQueryRepository).insertSecurityAudit(
            any(), eq(accountId), eq("HOST"), eq(hostId), eq(null),
            eq("INVOICE"), eq(invoiceId), eq("INVOICE_SEND_ACCESS_DENIED"), any(), eq(now)
        );
    }

    @Test
    void sendInvoice_whenNotExists_shouldThrow404E1a() {
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.empty());
        when(invoiceRepository.existsById(invoiceId)).thenReturn(false);

        assertThatThrownBy(() -> service.sendInvoice(invoiceId, new SendInvoiceRequest(List.of("IN_APP"), null, false)))
            .isInstanceOf(InvoiceDispatchException.class)
            .satisfies(ex -> assertThat(((InvoiceDispatchException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void batchPreviewAndBatchSend_shouldSeparateEligibleAndSkippedInvoices2a() {
        UUID validId = UUID.randomUUID();
        UUID draftId = UUID.randomUUID();
        UUID missingId = UUID.randomUUID();

        IssuanceContext validCtx = mockIssuedContext(validId, "ISSUED", 1_500_000L);
        IssuanceContext draftCtx = mockIssuedContext(draftId, "DRAFT", 1_500_000L);

        when(invoiceRepository.findIssuanceContext(validId, hostId)).thenReturn(Optional.of(validCtx));
        when(invoiceRepository.findIssuanceContext(draftId, hostId)).thenReturn(Optional.of(draftCtx));
        when(invoiceRepository.findIssuanceContext(missingId, hostId)).thenReturn(Optional.empty());
        when(invoiceRepository.existsById(missingId)).thenReturn(false);
        when(invoiceRepository.sumConfirmedPayments(validId, hostId)).thenReturn(0L);
        when(dispatchLogRepository.findLatestCreatedAtByInvoiceIds(any())).thenReturn(List.of());
        when(outboxRepository.findLatestCreatedAtByInvoiceIds(any())).thenReturn(List.of());

        var channelRow = mockChannels(customerId, customerAccountId, "ACTIVE", "khach@example.com", "Nguyen Van A", "0901234567");
        when(dispatchLogRepository.findCustomerActiveChannelsByIds(any())).thenReturn(List.of(channelRow));
        when(dispatchLogRepository.findCustomerActiveChannels(customerId)).thenReturn(Optional.of(channelRow));
        when(dispatchLogRepository.save(any(InvoiceDispatchLog.class))).thenAnswer(inv -> inv.getArgument(0));

        var preview = service.previewBatchSend(new BatchSendPreviewRequest(List.of(validId, draftId, missingId)));
        assertThat(preview.eligibleCount()).isEqualTo(1);
        assertThat(preview.skippedCount()).isEqualTo(2);

        var batchResult = service.sendInvoiceBatch(new BatchSendInvoiceRequest(List.of(validId, draftId, missingId), "Nhắc thanh toán", false));
        assertThat(batchResult.queuedCount()).isEqualTo(1);
        assertThat(batchResult.skippedCount()).isEqualTo(2);
    }

    @Test
    void getDispatchHistory_shouldReturnLogsWithSenderName() {
        IssuanceContext ctx = mockIssuedContext(invoiceId, "ISSUED", 2_000_000L);
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(ctx));

        InvoiceDispatchLog logEntry = InvoiceDispatchLog.create(
            invoiceId, hostId, customerId, accountId,
            List.of("IN_APP", "EMAIL"), "Nhắc thanh toán", false, Map.of(), 4, now
        );
        when(dispatchLogRepository.findByInvoiceIdAndHostIdOrderByCreatedAtDesc(invoiceId, hostId))
            .thenReturn(List.of(logEntry));
        AccountDisplayNameRow senderRow = mock(AccountDisplayNameRow.class);
        when(senderRow.getAccountId()).thenReturn(accountId);
        when(senderRow.getDisplayName()).thenReturn("Chủ trọ Minh");
        when(dispatchLogRepository.findAccountDisplayNames(any())).thenReturn(List.of(senderRow));

        var history = service.getDispatchHistory(invoiceId);
        assertThat(history).hasSize(1);
        assertThat(history.getFirst().sentByName()).isEqualTo("Chủ trọ Minh");
        assertThat(history.getFirst().customMessage()).isEqualTo("Nhắc thanh toán");
    }

    private IssuanceContext mockIssuedContext(UUID id, String lifecycle, long total) {
        IssuanceContext ctx = mock(IssuanceContext.class);
        lenient().when(ctx.getInvoiceId()).thenReturn(id);
        lenient().when(ctx.getLifecycle()).thenReturn(lifecycle);
        lenient().when(ctx.getInvoiceNumber()).thenReturn("INV-2026-001");
        lenient().when(ctx.getRoomCode()).thenReturn("P101");
        lenient().when(ctx.getBuildingName()).thenReturn("Nhà Trọ A");
        lenient().when(ctx.getCustomerId()).thenReturn(customerId);
        lenient().when(ctx.getCustomerFullName()).thenReturn("Nguyen Van A");
        lenient().when(ctx.getCustomerPhone()).thenReturn("0901234567");
        lenient().when(ctx.getCustomerEmail()).thenReturn("khach@example.com");
        lenient().when(ctx.getDueDate()).thenReturn(LocalDate.of(2026, 12, 15));
        lenient().when(ctx.getFromDate()).thenReturn(LocalDate.of(2026, 11, 1));
        lenient().when(ctx.getToDate()).thenReturn(LocalDate.of(2026, 11, 30));
        lenient().when(ctx.getPaymentReference()).thenReturn("PAY-P101-122026");
        lenient().when(ctx.getIssuedSnapshot()).thenReturn("{\"total\":" + total + ",\"lines\":[{\"name\":\"Tiền phòng\",\"quantity\":1,\"unitPrice\":" + total + ",\"amount\":" + total + "}]}");
        return ctx;
    }

    private CustomerActiveChannelRow mockChannels(UUID cid, UUID accId, String status, String email, String name, String phone) {
        return new CustomerActiveChannelRow() {
            @Override public UUID getCustomerId() { return cid; }
            @Override public UUID getAccountId() { return accId; }
            @Override public String getAccountStatus() { return status; }
            @Override public String getEmail() { return email; }
            @Override public String getFullName() { return name; }
            @Override public String getPhone() { return phone; }
        };
    }
}
