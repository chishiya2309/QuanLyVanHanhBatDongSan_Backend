package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationQueueStore.CustomerContact;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.PaymentConfirmedEvent;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.PaymentMethodType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.NotificationServiceImpl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentConfirmedUc63Test {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant FIXED_NOW = Instant.parse("2026-11-29T05:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void tcUc63_01_sepayBankTransferPaidCreatesInAppAndEmailWithSettledTitle() {
        UUID paymentId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID receiptId = UUID.randomUUID();

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKeyOrPaymentId("PAYMENT_CONFIRMED:" + paymentId, paymentId)).thenReturn(false);
        when(queueStore.findCustomerContact(customerId)).thenReturn(new CustomerContact(accountId, "tenant@example.com", "Nguyễn Văn A"));
        when(queueStore.enqueuePaymentConfirmedInCurrentTx(any(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(receiptId);

        var service = newService(hostId, true, queueStore);
        var event = new PaymentConfirmedEvent(
            paymentId, invoiceId, hostId, customerId, "HD-2026-11-001", "P101", "Tòa A",
            new BigDecimal("3500000"), PaymentMethodType.BANK_TRANSFER, FIXED_NOW,
            new BigDecimal("3500000"), new BigDecimal("0.00"), InvoicePaymentStatus.PAID, LocalDate.of(2026, 12, 5)
        );

        UUID result = service.notifyPaymentConfirmed(event);
        assertEquals(receiptId, result);
        verify(queueStore).enqueuePaymentConfirmedInCurrentTx(
            eq(paymentId), eq(hostId), eq(invoiceId), eq(customerId), eq(accountId), eq("tenant@example.com"),
            eq("PAYMENT_CONFIRMED:" + paymentId),
            contains("đã tất toán"),
            contains("chuyển khoản ngân hàng 3.500.000 VND"),
            eq("/invoices/customer/" + invoiceId),
            eq(true), eq(true), eq(FIXED_NOW)
        );
    }

    @Test
    void tcUc63_02_cashPaymentIncludesHostCashConfirmationText() {
        UUID paymentId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKeyOrPaymentId(anyString(), any())).thenReturn(false);
        when(queueStore.findCustomerContact(customerId)).thenReturn(new CustomerContact(accountId, "cash@example.com", "Khách Cash"));
        when(queueStore.enqueuePaymentConfirmedInCurrentTx(any(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(UUID.randomUUID());

        var service = newService(hostId, true, queueStore);
        var event = new PaymentConfirmedEvent(
            paymentId, invoiceId, hostId, customerId, "HD-2026-11-002", "P102", "Tòa A",
            new BigDecimal("2000000"), PaymentMethodType.CASH, FIXED_NOW,
            new BigDecimal("2000000"), BigDecimal.ZERO, InvoicePaymentStatus.PAID, LocalDate.of(2026, 12, 5)
        );

        service.notifyPaymentConfirmed(event);
        verify(queueStore).enqueuePaymentConfirmedInCurrentTx(
            eq(paymentId), eq(hostId), eq(invoiceId), eq(customerId), eq(accountId), eq("cash@example.com"),
            anyString(),
            contains("đã tất toán"),
            contains("Host đã xác nhận thu 2.000.000 VND tiền mặt"),
            eq("/invoices/customer/" + invoiceId),
            eq(true), eq(true), eq(FIXED_NOW)
        );
    }

    @Test
    void tcUc63_03_partialPaymentNeverClaimsSettledAndShowsExactRemaining() {
        UUID paymentId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKeyOrPaymentId(anyString(), any())).thenReturn(false);
        when(queueStore.findCustomerContact(customerId)).thenReturn(new CustomerContact(accountId, "part@example.com", "Khách Partial"));
        when(queueStore.enqueuePaymentConfirmedInCurrentTx(any(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(UUID.randomUUID());

        var service = newService(hostId, true, queueStore);
        var event = new PaymentConfirmedEvent(
            paymentId, invoiceId, hostId, customerId, "HD-2026-11-003", "P103", "Tòa A",
            new BigDecimal("1000000.00"), PaymentMethodType.CASH, FIXED_NOW,
            new BigDecimal("1000000.00"), new BigDecimal("2500000.00"), InvoicePaymentStatus.PARTIALLY_PAID, LocalDate.of(2026, 12, 5)
        );

        service.notifyPaymentConfirmed(event);
        verify(queueStore).enqueuePaymentConfirmedInCurrentTx(
            eq(paymentId), eq(hostId), eq(invoiceId), eq(customerId), eq(accountId), eq("part@example.com"),
            anyString(),
            argThat(title -> title.contains("thanh toán đợt") && !title.contains("tất toán")),
            argThat(body -> body.contains("1.000.000 VND") && body.contains("2.500.000 VND") && !body.contains("đã tất toán")),
            eq("/invoices/customer/" + invoiceId),
            eq(true), eq(true), eq(FIXED_NOW)
        );
    }

    @Test
    void tcUc63_04_routesChannelsForEmailDisabledAndEmailOnlyCustomer() {
        UUID hostId = UUID.randomUUID();
        UUID customerWithAcc = UUID.randomUUID();
        UUID customerEmailOnly = UUID.randomUUID();
        UUID accId = UUID.randomUUID();

        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKeyOrPaymentId(anyString(), any())).thenReturn(false);
        when(queueStore.findCustomerContact(customerWithAcc)).thenReturn(new CustomerContact(accId, "a@example.com", "A"));
        when(queueStore.findCustomerContact(customerEmailOnly)).thenReturn(new CustomerContact(null, "only@example.com", "B"));
        when(queueStore.enqueuePaymentConfirmedInCurrentTx(any(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any())).thenReturn(UUID.randomUUID());

        // Case 4a: emailEnabled = false -> IN_APP only
        var serviceNoEmail = newService(hostId, false, queueStore);
        UUID p1 = UUID.randomUUID();
        serviceNoEmail.notifyPaymentConfirmed(new PaymentConfirmedEvent(
            p1, UUID.randomUUID(), hostId, customerWithAcc, "HD-1", "P1", "B1",
            new BigDecimal("500000"), PaymentMethodType.CASH, FIXED_NOW,
            new BigDecimal("500000"), BigDecimal.ZERO, InvoicePaymentStatus.PAID, LocalDate.of(2026, 12, 5)
        ));
        verify(queueStore).enqueuePaymentConfirmedInCurrentTx(
            eq(p1), any(), any(), eq(customerWithAcc), eq(accId), isNull(),
            anyString(), anyString(), anyString(), anyString(), eq(true), eq(false), any()
        );

        // Case 4b: emailEnabled = true, customer has no Account -> EMAIL only
        var serviceEmail = newService(hostId, true, queueStore);
        UUID p2 = UUID.randomUUID();
        serviceEmail.notifyPaymentConfirmed(new PaymentConfirmedEvent(
            p2, UUID.randomUUID(), hostId, customerEmailOnly, "HD-2", "P2", "B1",
            new BigDecimal("500000"), PaymentMethodType.BANK_TRANSFER, FIXED_NOW,
            new BigDecimal("500000"), BigDecimal.ZERO, InvoicePaymentStatus.PAID, LocalDate.of(2026, 12, 5)
        ));
        verify(queueStore).enqueuePaymentConfirmedInCurrentTx(
            eq(p2), any(), any(), eq(customerEmailOnly), isNull(), eq("only@example.com"),
            anyString(), anyString(), anyString(), anyString(), eq(false), eq(true), any()
        );
    }

    @Test
    void tcUc63_05_preCheckExitsCleanlyOnDuplicatePaymentIdWithoutInsert() {
        UUID paymentId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKeyOrPaymentId("PAYMENT_CONFIRMED:" + paymentId, paymentId)).thenReturn(true);

        var service = newService(hostId, true, queueStore);
        UUID res = service.notifyPaymentConfirmed(new PaymentConfirmedEvent(
            paymentId, UUID.randomUUID(), hostId, UUID.randomUUID(), "HD-DUP", "P1", "B1",
            new BigDecimal("1000000"), PaymentMethodType.BANK_TRANSFER, FIXED_NOW,
            new BigDecimal("1000000"), BigDecimal.ZERO, InvoicePaymentStatus.PAID, LocalDate.of(2026, 12, 5)
        ));

        assertNull(res);
        verify(queueStore, never()).enqueuePaymentConfirmedInCurrentTx(
            any(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any()
        );
    }

    @Test
    void tcUc63_06_softSkipsWhenCustomerHasNeitherAccountNorEmail() {
        UUID paymentId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKeyOrPaymentId(anyString(), any())).thenReturn(false);
        when(queueStore.findCustomerContact(customerId)).thenReturn(new CustomerContact(null, "  ", "No Contact"));

        var service = newService(hostId, true, queueStore);
        UUID res = service.notifyPaymentConfirmed(new PaymentConfirmedEvent(
            paymentId, UUID.randomUUID(), hostId, customerId, "HD-NC", "P1", "B1",
            new BigDecimal("1000000"), PaymentMethodType.CASH, FIXED_NOW,
            new BigDecimal("1000000"), BigDecimal.ZERO, InvoicePaymentStatus.PAID, LocalDate.of(2026, 12, 5)
        ));

        assertNull(res);
        verify(queueStore, never()).enqueuePaymentConfirmedInCurrentTx(
            any(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any()
        );
    }

    @Test
    void tcUc63_07_propagatesSystemExceptionToTriggerAtomicParentRollback() {
        UUID paymentId = UUID.randomUUID();
        UUID hostId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        var queueStore = mock(NotificationQueueStore.class);
        when(queueStore.existsByEventKeyOrPaymentId(anyString(), any())).thenReturn(false);
        when(queueStore.findCustomerContact(customerId)).thenReturn(new CustomerContact(UUID.randomUUID(), "a@b.com", "A"));
        when(queueStore.enqueuePaymentConfirmedInCurrentTx(any(), any(), any(), any(), any(), any(), anyString(),
            anyString(), anyString(), anyString(), anyBoolean(), anyBoolean(), any()))
            .thenThrow(new IllegalStateException("Simulated DB failure"));

        var service = newService(hostId, true, queueStore);
        var event = new PaymentConfirmedEvent(
            paymentId, UUID.randomUUID(), hostId, customerId, "HD-ERR", "P1", "B1",
            new BigDecimal("1000000"), PaymentMethodType.CASH, FIXED_NOW,
            new BigDecimal("1000000"), BigDecimal.ZERO, InvoicePaymentStatus.PAID, LocalDate.of(2026, 12, 5)
        );

        assertThrows(IllegalStateException.class, () -> service.notifyPaymentConfirmed(event));
    }

    private NotificationServiceImpl newService(UUID hostId, boolean emailEnabled, NotificationQueueStore queueStore) {
        var invoiceRepo = mock(InvoiceRepository.class);
        var settingsRepo = mock(HostNotificationSettingsRepository.class);
        var settings = HostNotificationSettings.defaults(hostId);
        settings.setEmailEnabled(emailEnabled);
        when(settingsRepo.getOrDefault(hostId)).thenReturn(settings);
        var authProps = new AuthProperties("issuer", "aud", "priv", "pub", "https://rentops.cloud",
            "https://rentops.cloud/auth/callback", true, false);
        return new NotificationServiceImpl(invoiceRepo, settingsRepo, queueStore, authProps, JSON, FIXED_CLOCK, 10);
    }
}
