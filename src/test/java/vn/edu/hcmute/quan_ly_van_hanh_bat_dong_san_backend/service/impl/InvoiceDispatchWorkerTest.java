package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog.Status;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.BrevoInvoiceDispatchEmailSender;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationEntities;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceDispatchLogRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceDispatchLogRepository.CustomerActiveChannelRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository.IssuanceContext;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceDispatchWorkerTest {

    @Mock private InvoiceDispatchLogRepository dispatchLogRepository;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private PaymentQRService paymentQRService;
    @Mock private BrevoInvoiceDispatchEmailSender emailSender;
    @Mock private EntityManager entities;
    @Mock private AuthProperties authProperties;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private TypedQuery<NotificationEntities.Event> eventQuery;
    @Mock private Query nativeQuery;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Instant now = Instant.parse("2026-12-06T04:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);

    private UUID hostId;
    private UUID invoiceId;
    private UUID customerId;
    private UUID customerAccountId;
    private UUID senderAccountId;
    private InvoiceDispatchWorker worker;

    @BeforeEach
    void setUp() {
        hostId = UUID.randomUUID();
        invoiceId = UUID.randomUUID();
        customerId = UUID.randomUUID();
        customerAccountId = UUID.randomUUID();
        senderAccountId = UUID.randomUUID();

        lenient().when(transactionManager.getTransaction(any(TransactionDefinition.class)))
            .thenReturn(new SimpleTransactionStatus());
        lenient().when(authProperties.frontendOrigin()).thenReturn("http://localhost:5173");
        lenient().when(entities.createQuery(anyString(), eq(NotificationEntities.Event.class))).thenReturn(eventQuery);
        lenient().when(eventQuery.setParameter(anyString(), any())).thenReturn(eventQuery);
        lenient().when(eventQuery.getResultList()).thenReturn(List.of());
        lenient().when(entities.createNativeQuery(anyString())).thenReturn(nativeQuery);
        lenient().when(nativeQuery.setParameter(anyInt(), any())).thenReturn(nativeQuery);
        lenient().when(nativeQuery.executeUpdate()).thenReturn(1);

        worker = new InvoiceDispatchWorker(
            dispatchLogRepository,
            invoiceRepository,
            paymentQRService,
            emailSender,
            entities,
            authProperties,
            objectMapper,
            clock,
            transactionManager
        );
    }

    @Test
    void dispatch_whenUnpaid_shouldSendInAppAndEmailWithVietQr() {
        InvoiceDispatchLog logEntry = InvoiceDispatchLog.create(
            invoiceId, hostId, customerId, senderAccountId,
            List.of("IN_APP", "EMAIL"), "Nhờ bạn thanh toán sớm", false,
            Map.of("invoiceNumber", "INV-001", "total", 3_000_000L, "paidAmount", 500_000L, "remaining", 2_500_000L, "dueDate", "2026-12-15"),
            4, now
        );

        IssuanceContext invoiceCtx = mockInvoiceCtx(3_000_000L);
        when(dispatchLogRepository.findSingleForClaim(logEntry.getId(), now)).thenReturn(Optional.of(logEntry));
        when(dispatchLogRepository.findById(logEntry.getId())).thenReturn(Optional.of(logEntry));
        when(dispatchLogRepository.findCustomerActiveChannels(customerId)).thenReturn(Optional.of(mockCustomer()));
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(invoiceCtx));
        when(invoiceRepository.sumConfirmedPayments(invoiceId, hostId)).thenReturn(500_000L);
        when(paymentQRService.transfer(eq(invoiceId), eq("ISSUED"), any(), eq("PAY-001"), eq(BigDecimal.valueOf(2_500_000L))))
            .thenReturn(new PaymentQRService.Transfer("READY", "Vietcombank", "0123456789", "NGUYEN VAN CHU", "PAY-001", BigDecimal.valueOf(2_500_000L), "BASE64_QR_PNG"));

        worker.dispatch(logEntry.getId());

        assertThat(logEntry.getStatus()).isEqualTo(Status.SUCCEEDED);
        assertThat(logEntry.getChannelStates()).containsEntry("IN_APP", "SUCCEEDED").containsEntry("EMAIL", "SUCCEEDED");
        assertThat(logEntry.getNotificationId()).isNotNull();

        ArgumentCaptor<String> htmlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> textCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> qrCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSender).send(eq("khach@example.com"), anyString(), htmlCaptor.capture(), textCaptor.capture(), qrCaptor.capture());
        assertThat(qrCaptor.getValue()).isEqualTo("BASE64_QR_PNG");
        assertThat(textCaptor.getValue()).contains("Nhờ bạn thanh toán sớm");
        assertThat(htmlCaptor.getValue()).contains("Vietcombank").contains("vietqr-thanh-toan.png");
    }

    @Test
    void dispatch_whenPaidResend3b_shouldOmitQrAndShowPaidLabel() {
        InvoiceDispatchLog logEntry = InvoiceDispatchLog.create(
            invoiceId, hostId, customerId, senderAccountId,
            List.of("EMAIL"), null, true,
            Map.of("invoiceNumber", "INV-001", "total", 3_000_000L, "paidAmount", 3_000_000L, "remaining", 0L, "dueDate", "2026-12-15"),
            4, now
        );

        IssuanceContext invoiceCtx = mockInvoiceCtx(3_000_000L);
        when(dispatchLogRepository.findSingleForClaim(logEntry.getId(), now)).thenReturn(Optional.of(logEntry));
        when(dispatchLogRepository.findById(logEntry.getId())).thenReturn(Optional.of(logEntry));
        when(dispatchLogRepository.findCustomerActiveChannels(customerId)).thenReturn(Optional.of(mockCustomer()));
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(invoiceCtx));
        when(invoiceRepository.sumConfirmedPayments(invoiceId, hostId)).thenReturn(3_000_000L);

        worker.dispatch(logEntry.getId());

        assertThat(logEntry.getStatus()).isEqualTo(Status.SUCCEEDED);
        verifyNoInteractions(paymentQRService);
        ArgumentCaptor<String> htmlCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSender).send(eq("khach@example.com"), anyString(), htmlCaptor.capture(), anyString(), isNull());
        assertThat(htmlCaptor.getValue()).contains("ĐÃ THANH TOÁN ĐẦY ĐỦ");
    }

    @Test
    void dispatch_whenBrevoFailsE9a_shouldKeepInAppSucceededAndScheduleRetry() {
        InvoiceDispatchLog logEntry = InvoiceDispatchLog.create(
            invoiceId, hostId, customerId, senderAccountId,
            List.of("IN_APP", "EMAIL"), null, false,
            Map.of("invoiceNumber", "INV-001", "total", 1_000_000L, "paidAmount", 0L, "remaining", 1_000_000L, "dueDate", "2026-12-15"),
            3, now
        );

        IssuanceContext invoiceCtx = mockInvoiceCtx(1_000_000L);
        when(dispatchLogRepository.findSingleForClaim(logEntry.getId(), now)).thenReturn(Optional.of(logEntry));
        when(dispatchLogRepository.findById(logEntry.getId())).thenReturn(Optional.of(logEntry));
        when(dispatchLogRepository.findCustomerActiveChannels(customerId)).thenReturn(Optional.of(mockCustomer()));
        when(invoiceRepository.findIssuanceContext(invoiceId, hostId)).thenReturn(Optional.of(invoiceCtx));
        when(invoiceRepository.sumConfirmedPayments(invoiceId, hostId)).thenReturn(0L);
        when(paymentQRService.transfer(any(), any(), any(), any(), any())).thenReturn(null);
        doThrow(new RuntimeException("Brevo 503 timeout"))
            .when(emailSender).send(anyString(), anyString(), anyString(), anyString(), any());

        worker.dispatch(logEntry.getId());

        assertThat(logEntry.getStatus()).isEqualTo(Status.PARTIAL_FAILED);
        assertThat(logEntry.getChannelStates()).containsEntry("IN_APP", "SUCCEEDED").containsEntry("EMAIL", "FAILED");
        assertThat(logEntry.getAttemptCount()).isEqualTo(1);
        assertThat(logEntry.getNextRetryAt()).isEqualTo(now.plusSeconds(30));
        assertThat(logEntry.getLastError()).contains("Brevo 503 timeout");

        // Retry #2 succeeds for EMAIL -> IN_APP must NOT be re-persisted
        doNothing().when(emailSender).send(anyString(), anyString(), anyString(), anyString(), any());
        worker.dispatch(logEntry.getId());

        assertThat(logEntry.getStatus()).isEqualTo(Status.SUCCEEDED);
        assertThat(logEntry.getChannelStates()).containsEntry("IN_APP", "SUCCEEDED").containsEntry("EMAIL", "SUCCEEDED");
        verify(entities, times(2)).persist(any()); // Only Event + Receipt from attempt #1, never duplicated on retry
    }

    private CustomerActiveChannelRow mockCustomer() {
        return new CustomerActiveChannelRow() {
            @Override public UUID getCustomerId() { return customerId; }
            @Override public UUID getAccountId() { return customerAccountId; }
            @Override public String getAccountStatus() { return "ACTIVE"; }
            @Override public String getEmail() { return "khach@example.com"; }
            @Override public String getFullName() { return "Nguyen Van A"; }
            @Override public String getPhone() { return "0901234567"; }
        };
    }

    private IssuanceContext mockInvoiceCtx(long total) {
        IssuanceContext ctx = mock(IssuanceContext.class);
        lenient().when(ctx.getInvoiceId()).thenReturn(invoiceId);
        lenient().when(ctx.getLifecycle()).thenReturn("ISSUED");
        lenient().when(ctx.getPaymentReference()).thenReturn("PAY-001");
        lenient().when(ctx.getIssuedSnapshot()).thenReturn("{\"total\":" + total + ",\"lines\":[]}");
        return ctx;
    }
}
