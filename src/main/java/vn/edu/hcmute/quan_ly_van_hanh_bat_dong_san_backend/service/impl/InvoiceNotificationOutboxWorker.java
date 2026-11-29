package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HostNotificationSettings;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox.ChannelStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox.Status;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceNotificationOutboxRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class InvoiceNotificationOutboxWorker implements InvoiceNotificationTrigger {
    private static final Duration LEASE_DURATION = Duration.ofMinutes(2);
    private static final int BATCH_LIMIT = 20;
    private static final long[] RETRY_BACKOFF_SECONDS = {300L, 900L, 3600L};

    private final InvoiceNotificationOutboxRepository outboxRepository;
    private final HostNotificationSettingsRepository hostSettingsRepository;
    private final ObjectProvider<ChannelAdapter> adaptersProvider;
    private final TransactionTemplate requiresNewTx;
    private final Clock clock;
    private final ExecutorService asyncExecutor = Executors.newVirtualThreadPerTaskExecutor();

    public InvoiceNotificationOutboxWorker(InvoiceNotificationOutboxRepository outboxRepository,
                                           ObjectProvider<ChannelAdapter> adaptersProvider,
                                           PlatformTransactionManager transactionManager,
                                           Clock clock) {
        this(outboxRepository, null, adaptersProvider, transactionManager, clock);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public InvoiceNotificationOutboxWorker(InvoiceNotificationOutboxRepository outboxRepository,
                                           HostNotificationSettingsRepository hostSettingsRepository,
                                           ObjectProvider<ChannelAdapter> adaptersProvider,
                                           PlatformTransactionManager transactionManager,
                                           Clock clock) {
        this.outboxRepository = outboxRepository;
        this.hostSettingsRepository = hostSettingsRepository;
        this.adaptersProvider = adaptersProvider;
        this.clock = clock;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInvoiceIssued(InvoiceIssuedNotificationEvent event) {
        if (event == null || event.outboxId() == null) return;
        CompletableFuture.runAsync(() -> {
            try {
                dispatch(event.outboxId());
            } catch (RuntimeException ex) {
                log.warn("Async UC61 notification dispatch failed for outbox {}", event.outboxId(), ex);
            }
        }, asyncExecutor);
    }

    @Scheduled(cron = "${app.notifications.invoice-outbox-cron:*/5 * * * * *}")
    public void scheduledDispatch() {
        try {
            dispatchPendingBatch();
        } catch (RuntimeException ex) {
            log.warn("Scheduled UC61 notification poll failed", ex);
        }
    }

    @Override
    public void dispatchPendingBatch() {
        Instant now = clock.instant();
        Instant leaseUntil = now.plus(LEASE_DURATION);
        List<UUID> claimed = requiresNewTx.execute(status -> {
            var batch = outboxRepository.findReadyForClaim(now, PageRequest.of(0, BATCH_LIMIT));
            if (batch != null && !batch.isEmpty()) {
                batch.forEach(item -> item.markClaimed(leaseUntil, now));
                return batch.stream().map(InvoiceNotificationOutbox::getId).toList();
            }
            return outboxRepository.claimReadyBatch(now, leaseUntil, BATCH_LIMIT);
        });
        if (claimed == null || claimed.isEmpty()) return;
        for (UUID id : claimed) {
            try {
                processClaimed(id);
            } catch (RuntimeException ex) {
                log.warn("Failed processing claimed outbox {}", id, ex);
            }
        }
    }

    @Override
    public void dispatch(UUID outboxId) {
        Instant now = clock.instant();
        Instant leaseUntil = now.plus(LEASE_DURATION);
        UUID claimed = requiresNewTx.execute(status -> outboxRepository.findSingleForClaim(outboxId, now)
            .map(item -> {
                item.markClaimed(leaseUntil, now);
                return item.getId();
            })
            .orElseGet(() -> outboxRepository.claimSingle(outboxId, now, leaseUntil).orElse(null)));
        if (claimed == null) return;
        processClaimed(claimed);
    }

    private void processClaimed(UUID outboxId) {
        SnapshotContext context = requiresNewTx.execute(status -> {
            var outbox = outboxRepository.findById(outboxId).orElse(null);
            if (outbox == null) return null;
            var customer = outboxRepository.findCustomerChannels(outbox.getCustomerId()).orElse(null);
            var settings = hostSettingsRepository != null
                ? hostSettingsRepository.getOrDefault(outbox.getHostId())
                : HostNotificationSettings.defaults(outbox.getHostId());
            return new SnapshotContext(outbox, customer, settings);
        });
        if (context == null) return;

        var outbox = context.outbox();
        var customer = context.customer();
        var hostSettings = context.settings();
        var adapters = adaptersProvider.stream()
            .collect(Collectors.toMap(ChannelAdapter::channel, Function.identity(), (a, b) -> a));

        boolean hasInApp = customer != null && customer.getAccountId() != null;
        boolean hasEmail = hostSettings.isEmailEnabled()
            && customer != null && customer.getEmail() != null && !customer.getEmail().isBlank();
        var channelStates = new LinkedHashMap<>(outbox.getChannelStates() == null ? Map.of() : outbox.getChannelStates());

        if (!hasInApp && !hasEmail) {
            channelStates.put(Channel.IN_APP.name(), ChannelStatus.UNAVAILABLE.name());
            channelStates.put(Channel.EMAIL.name(), ChannelStatus.UNAVAILABLE.name());
            Instant now = clock.instant();
            log.warn("Không tìm thấy đích gửi thông báo cho khách thuê đại diện của hóa đơn {}", outbox.getInvoiceId());
            requiresNewTx.executeWithoutResult(tx -> {
                var fresh = outboxRepository.findById(outboxId).orElse(null);
                if (fresh != null) {
                    fresh.markAttemptOutcome(Status.NO_CHANNEL, channelStates, fresh.getAttemptCount() + 1,
                        now, "Khách thuê chưa có tài khoản ứng dụng hoặc email hợp lệ.", now);
                }
            });
            return;
        }

        var payload = new DeliveryPayload(
            outbox.getId(),
            outbox.getInvoiceId(),
            outbox.getHostId(),
            outbox.getCustomerId(),
            customer != null ? customer.getFullName() : null,
            customer != null ? customer.getEmail() : null,
            customer != null ? customer.getAccountId() : null,
            outbox.getPayload()
        );

        int succeededCount = 0;
        int failedCount = 0;
        StringBuilder errors = new StringBuilder();

        for (Channel channel : List.of(Channel.IN_APP, Channel.EMAIL, Channel.PUSH)) {
            String previous = channelStates.get(channel.name());
            if (ChannelStatus.SUCCEEDED.name().equals(previous)) {
                succeededCount++;
                continue;
            }
            boolean availableForCustomer = switch (channel) {
                case IN_APP -> hasInApp;
                case EMAIL -> hasEmail;
                case PUSH -> hasInApp && adapters.containsKey(Channel.PUSH);
            };
            if (!availableForCustomer) {
                channelStates.put(channel.name(), ChannelStatus.UNAVAILABLE.name());
                continue;
            }
            ChannelAdapter adapter = adapters.get(channel);
            if (adapter == null) {
                if (channel == Channel.IN_APP) {
                    channelStates.put(Channel.IN_APP.name(), ChannelStatus.SUCCEEDED.name());
                    succeededCount++;
                } else {
                    channelStates.put(channel.name(), ChannelStatus.UNAVAILABLE.name());
                }
                continue;
            }
            try {
                adapter.send(payload);
                channelStates.put(channel.name(), ChannelStatus.SUCCEEDED.name());
                succeededCount++;
            } catch (RuntimeException ex) {
                channelStates.put(channel.name(), ChannelStatus.FAILED.name());
                failedCount++;
                if (!errors.isEmpty()) errors.append("; ");
                errors.append(channel.name()).append(": ").append(ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName());
            }
        }

        Instant now = clock.instant();
        final int finalSucceeded = succeededCount;
        final int finalFailed = failedCount;
        final String finalError = errors.isEmpty() ? null : errors.toString();

        requiresNewTx.executeWithoutResult(tx -> {
            var fresh = outboxRepository.findById(outboxId).orElse(null);
            if (fresh == null) return;
            int nextAttempt = fresh.getAttemptCount() + 1;
            int effectiveMaxAttempts = Math.min(fresh.getMaxAttempts(), 4); // 1 initial + up to 3 retries
            Status nextStatus;
            Instant nextRetry = now;
            if (finalFailed == 0 && finalSucceeded > 0) {
                nextStatus = Status.SUCCEEDED;
            } else if (finalFailed == 0) {
                nextStatus = Status.NO_CHANNEL;
            } else if (nextAttempt >= effectiveMaxAttempts) {
                nextStatus = finalSucceeded > 0 ? Status.PARTIAL_FAILED : Status.FAILED;
            } else {
                nextStatus = finalSucceeded > 0 ? Status.PARTIAL_FAILED : Status.PENDING;
                long backoffSeconds = RETRY_BACKOFF_SECONDS[Math.min(nextAttempt - 1, RETRY_BACKOFF_SECONDS.length - 1)];
                nextRetry = now.plusSeconds(backoffSeconds);
            }
            fresh.markAttemptOutcome(nextStatus, channelStates, nextAttempt, nextRetry, finalError, now);
        });
    }

    private record SnapshotContext(InvoiceNotificationOutbox outbox,
                                   InvoiceNotificationOutboxRepository.CustomerChannels customer,
                                   HostNotificationSettings settings) {}
}
