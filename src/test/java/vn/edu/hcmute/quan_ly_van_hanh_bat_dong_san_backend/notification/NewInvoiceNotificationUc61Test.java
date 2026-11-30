package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox.ChannelStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox.Status;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceNotificationOutboxRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.Channel;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.ChannelAdapter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.DeliveryPayload;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.InvoiceNotificationOutboxWorker;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NewInvoiceNotificationUc61Test {
    private static final Instant NOW = Instant.parse("2026-11-28T01:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void formatsStandardInvoiceWithActionUrlAndPaymentReference() {
        UUID invoiceId = UUID.randomUUID();
        var payload = new DeliveryPayload(
            UUID.randomUUID(), invoiceId, UUID.randomUUID(), UUID.randomUUID(),
            "Nguyễn Văn A", "a@example.com", UUID.randomUUID(),
            Map.of(
                "invoiceNumber", "HD-2026-11-001",
                "roomCode", "P102",
                "buildingName", "Tòa A",
                "total", 3500000L,
                "remaining", 3500000L,
                "dueDate", "2026-12-05",
                "paymentReference", "RENTOPS-P102-1126",
                "zeroAmount", false
            )
        );

        var formatted = NewInvoiceContentFormatter.format(payload, "https://rentops.cloud");
        assertEquals("/invoices/customer/" + invoiceId, formatted.actionUrl());
        assertTrue(formatted.title().contains("12/2026"));
        assertTrue(formatted.title().contains("đã được phát hành"));
        assertTrue(formatted.plainBody().contains("RENTOPS-P102-1126"));
        assertTrue(formatted.htmlBody().contains("https://rentops.cloud/invoices/customer/" + invoiceId));
        assertTrue(formatted.htmlBody().contains("RENTOPS-P102-1126"));
    }

    @Test
    void formatsZeroAmountInvoiceAsSettledWithoutPaymentReferenceQr() {
        UUID invoiceId = UUID.randomUUID();
        var payload = new DeliveryPayload(
            UUID.randomUUID(), invoiceId, UUID.randomUUID(), UUID.randomUUID(),
            "Nguyễn Văn B", "b@example.com", UUID.randomUUID(),
            Map.of(
                "invoiceNumber", "HD-2026-11-002",
                "roomCode", "P201",
                "total", 0L,
                "dueDate", "2026-12-05",
                "zeroAmount", true
            )
        );

        var formatted = NewInvoiceContentFormatter.format(payload, "https://rentops.cloud");
        assertTrue(formatted.title().contains("đã được tất toán (0 VND)"));
        assertTrue(formatted.plainBody().contains("không phát sinh công nợ"));
        assertFalse(formatted.htmlBody().contains("Mã nhận diện thanh toán"));
    }

    @Test
    void dispatchesBothInAppAndEmailWhenEnabled() {
        UUID hostId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        var outbox = InvoiceNotificationOutbox.newInvoice(invoiceId, hostId, customerId, Map.of("total", 1000000L), NOW);

        var inAppCalls = new AtomicInteger();
        var emailCalls = new AtomicInteger();
        var worker = buildWorker(outbox, customerChannels(UUID.randomUUID(), "tenant@example.com", "Tenant"),
            HostNotificationSettings.defaults(hostId),
            adapter(Channel.IN_APP, p -> inAppCalls.incrementAndGet()),
            adapter(Channel.EMAIL, p -> emailCalls.incrementAndGet()));

        worker.dispatch(outbox.getId());

        assertEquals(1, inAppCalls.get());
        assertEquals(1, emailCalls.get());
        assertEquals(Status.SUCCEEDED, outbox.getStatus());
        assertEquals(ChannelStatus.SUCCEEDED.name(), outbox.getChannelStates().get("IN_APP"));
        assertEquals(ChannelStatus.SUCCEEDED.name(), outbox.getChannelStates().get("EMAIL"));
    }

    @Test
    void skipsEmailWhenHostDisablesEmailEnabled() {
        UUID hostId = UUID.randomUUID();
        var outbox = InvoiceNotificationOutbox.newInvoice(UUID.randomUUID(), hostId, UUID.randomUUID(), Map.of("total", 1000000L), NOW);
        var settings = HostNotificationSettings.defaults(hostId);
        settings.setEmailEnabled(false);

        var emailCalls = new AtomicInteger();
        var worker = buildWorker(outbox, customerChannels(UUID.randomUUID(), "tenant@example.com", "Tenant"),
            settings,
            adapter(Channel.IN_APP, p -> {}),
            adapter(Channel.EMAIL, p -> emailCalls.incrementAndGet()));

        worker.dispatch(outbox.getId());

        assertEquals(0, emailCalls.get());
        assertEquals(Status.SUCCEEDED, outbox.getStatus());
        assertEquals(ChannelStatus.SUCCEEDED.name(), outbox.getChannelStates().get("IN_APP"));
        assertEquals(ChannelStatus.UNAVAILABLE.name(), outbox.getChannelStates().get("EMAIL"));
    }

    @Test
    void sendsEmailOnlyWhenCustomerHasNoAppAccount() {
        UUID hostId = UUID.randomUUID();
        var outbox = InvoiceNotificationOutbox.newInvoice(UUID.randomUUID(), hostId, UUID.randomUUID(), Map.of("total", 1000000L), NOW);

        var inAppCalls = new AtomicInteger();
        var emailCalls = new AtomicInteger();
        var worker = buildWorker(outbox, customerChannels(null, "noapp@example.com", "No App"),
            HostNotificationSettings.defaults(hostId),
            adapter(Channel.IN_APP, p -> inAppCalls.incrementAndGet()),
            adapter(Channel.EMAIL, p -> emailCalls.incrementAndGet()));

        worker.dispatch(outbox.getId());

        assertEquals(0, inAppCalls.get());
        assertEquals(1, emailCalls.get());
        assertEquals(Status.SUCCEEDED, outbox.getStatus());
        assertEquals(ChannelStatus.UNAVAILABLE.name(), outbox.getChannelStates().get("IN_APP"));
        assertEquals(ChannelStatus.SUCCEEDED.name(), outbox.getChannelStates().get("EMAIL"));
    }

    @Test
    void marksNoChannelWhenCustomerHasNeitherAccountNorEmail() {
        UUID hostId = UUID.randomUUID();
        var outbox = InvoiceNotificationOutbox.newInvoice(UUID.randomUUID(), hostId, UUID.randomUUID(), Map.of("total", 1000000L), NOW);

        var worker = buildWorker(outbox, customerChannels(null, "  ", "No Contact"),
            HostNotificationSettings.defaults(hostId),
            adapter(Channel.IN_APP, p -> {}),
            adapter(Channel.EMAIL, p -> {}));

        worker.dispatch(outbox.getId());

        assertEquals(Status.NO_CHANNEL, outbox.getStatus());
    }

    @Test
    void schedulesExponentialBackoffRetryWhenEmailFailsWhileInAppSucceeds() {
        UUID hostId = UUID.randomUUID();
        var outbox = InvoiceNotificationOutbox.newInvoice(UUID.randomUUID(), hostId, UUID.randomUUID(), Map.of("total", 1000000L), NOW);

        var worker = buildWorker(outbox, customerChannels(UUID.randomUUID(), "tenant@example.com", "Tenant"),
            HostNotificationSettings.defaults(hostId),
            adapter(Channel.IN_APP, p -> {}),
            adapter(Channel.EMAIL, p -> { throw new IllegalStateException("Brevo 503"); }));

        worker.dispatch(outbox.getId());

        assertEquals(Status.PARTIAL_FAILED, outbox.getStatus());
        assertEquals(ChannelStatus.SUCCEEDED.name(), outbox.getChannelStates().get("IN_APP"));
        assertEquals(ChannelStatus.FAILED.name(), outbox.getChannelStates().get("EMAIL"));
        assertEquals(NOW.plusSeconds(300), outbox.getNextRetryAt());
        assertTrue(outbox.getLastError().contains("Brevo 503"));
    }

    @SuppressWarnings("unchecked")
    private InvoiceNotificationOutboxWorker buildWorker(InvoiceNotificationOutbox outbox,
                                                        InvoiceNotificationOutboxRepository.CustomerChannels channels,
                                                        HostNotificationSettings settings,
                                                        ChannelAdapter... adapters) {
        var outboxRepo = mock(InvoiceNotificationOutboxRepository.class);
        when(outboxRepo.findSingleForClaim(eq(outbox.getId()), any())).thenReturn(Optional.of(outbox));
        when(outboxRepo.findById(outbox.getId())).thenReturn(Optional.of(outbox));
        when(outboxRepo.findCustomerChannels(outbox.getCustomerId())).thenReturn(Optional.of(channels));

        var settingsRepo = mock(HostNotificationSettingsRepository.class);
        when(settingsRepo.getOrDefault(outbox.getHostId())).thenReturn(settings);

        ObjectProvider<ChannelAdapter> provider = mock(ObjectProvider.class);
        when(provider.stream()).thenAnswer(inv -> Stream.of(adapters));

        PlatformTransactionManager txManager = new PlatformTransactionManager() {
            @Override public TransactionStatus getTransaction(TransactionDefinition definition) { return new SimpleTransactionStatus(); }
            @Override public void commit(TransactionStatus status) {}
            @Override public void rollback(TransactionStatus status) {}
        };

        return new InvoiceNotificationOutboxWorker(outboxRepo, settingsRepo, provider, txManager, FIXED_CLOCK);
    }

    private InvoiceNotificationOutboxRepository.CustomerChannels customerChannels(UUID accountId, String email, String fullName) {
        return new InvoiceNotificationOutboxRepository.CustomerChannels() {
            @Override public UUID getAccountId() { return accountId; }
            @Override public String getEmail() { return email; }
            @Override public String getFullName() { return fullName; }
        };
    }

    private ChannelAdapter adapter(Channel channel, java.util.function.Consumer<DeliveryPayload> handler) {
        return new ChannelAdapter() {
            @Override public Channel channel() { return channel; }
            @Override public void send(DeliveryPayload payload) { handler.accept(payload); }
        };
    }
}
