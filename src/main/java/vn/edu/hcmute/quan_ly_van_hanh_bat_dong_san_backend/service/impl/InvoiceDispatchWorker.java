package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog.ChannelStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog.Status;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.BrevoInvoiceDispatchEmailSender;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.InvoiceDispatchContentFormatter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.InvoiceDispatchContentFormatter.FormattedDispatchContent;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationEntities;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceDispatchLogRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceDispatchLogRepository.CustomerActiveChannelRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository.IssuanceContext;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDispatchService.InvoiceDispatchQueuedEvent;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentQRService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@Slf4j
public class InvoiceDispatchWorker {
    private static final Duration LEASE_DURATION = Duration.ofMinutes(2);
    private static final int BATCH_LIMIT = 20;
    private static final long[] RETRY_BACKOFF_SECONDS = { 30L, 120L, 300L };

    private final InvoiceDispatchLogRepository dispatchLogRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentQRService paymentQRService;
    private final BrevoInvoiceDispatchEmailSender emailSender;
    private final EntityManager entities;
    private final AuthProperties authProperties;
    private final ObjectMapper json;
    private final Clock clock;
    private final TransactionTemplate requiresNewTx;
    private final ExecutorService asyncExecutor = Executors.newVirtualThreadPerTaskExecutor();

    public InvoiceDispatchWorker(InvoiceDispatchLogRepository dispatchLogRepository,
                                 InvoiceRepository invoiceRepository,
                                 PaymentQRService paymentQRService,
                                 BrevoInvoiceDispatchEmailSender emailSender,
                                 EntityManager entities,
                                 AuthProperties authProperties,
                                 ObjectMapper json,
                                 Clock clock,
                                 PlatformTransactionManager transactionManager) {
        this.dispatchLogRepository = dispatchLogRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentQRService = paymentQRService;
        this.emailSender = emailSender;
        this.entities = entities;
        this.authProperties = authProperties;
        this.json = json;
        this.clock = clock;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDispatchQueued(InvoiceDispatchQueuedEvent event) {
        if (event == null || event.dispatchId() == null) {
            return;
        }
        CompletableFuture.runAsync(() -> {
            try {
                dispatch(event.dispatchId());
            } catch (RuntimeException ex) {
                log.warn("Async UC51 invoice dispatch failed for dispatchId={}", event.dispatchId(), ex);
            }
        }, asyncExecutor);
    }

    @Scheduled(cron = "${app.notifications.invoice-dispatch-cron:*/5 * * * * *}")
    public void scheduledDispatch() {
        try {
            dispatchPendingBatch();
        } catch (RuntimeException ex) {
            log.warn("Scheduled UC51 invoice dispatch poll failed", ex);
        }
    }

    public void dispatchPendingBatch() {
        Instant now = clock.instant();
        Instant leaseUntil = now.plus(LEASE_DURATION);
        List<UUID> claimed = requiresNewTx.execute(status -> {
            var batch = dispatchLogRepository.findReadyForClaim(now, PageRequest.of(0, BATCH_LIMIT));
            batch.forEach(item -> item.markClaimed(leaseUntil, now));
            return batch.stream().map(InvoiceDispatchLog::getId).toList();
        });
        if (claimed == null || claimed.isEmpty()) {
            return;
        }
        for (UUID id : claimed) {
            try {
                processClaimed(id);
            } catch (RuntimeException ex) {
                log.warn("Failed processing claimed UC51 dispatch {}", id, ex);
            }
        }
    }

    public void dispatch(UUID dispatchId) {
        Instant now = clock.instant();
        Instant leaseUntil = now.plus(LEASE_DURATION);
        UUID claimed = requiresNewTx.execute(status -> dispatchLogRepository.findSingleForClaim(dispatchId, now)
            .map(item -> {
                item.markClaimed(leaseUntil, now);
                return item.getId();
            }).orElse(null));
        if (claimed == null) {
            return;
        }
        processClaimed(claimed);
    }

    private void processClaimed(UUID dispatchId) {
        DispatchContext ctx = requiresNewTx.execute(status -> {
            var logEntry = dispatchLogRepository.findById(dispatchId).orElse(null);
            if (logEntry == null) {
                return null;
            }
            var customer = dispatchLogRepository.findCustomerActiveChannels(logEntry.getCustomerId()).orElse(null);
            var invoiceCtx = invoiceRepository.findIssuanceContext(logEntry.getInvoiceId(), logEntry.getHostId()).orElse(null);
            long paidAmount = invoiceRepository.sumConfirmedPayments(logEntry.getInvoiceId(), logEntry.getHostId());
            return new DispatchContext(logEntry, customer, invoiceCtx, paidAmount);
        });
        if (ctx == null) {
            return;
        }

        InvoiceDispatchLog logEntry = ctx.dispatchLog();
        CustomerActiveChannelRow customer = ctx.customer();
        IssuanceContext invoiceCtx = ctx.invoiceContext();

        Map<String, Object> workingPayload = new LinkedHashMap<>(
            logEntry.getPayload() == null ? Map.of() : logEntry.getPayload()
        );
        InvoiceIssuanceService.Snapshot snapshot = invoiceCtx != null
            ? parseSnapshot(invoiceCtx.getIssuedSnapshot())
            : null;
        long total = snapshot != null ? snapshot.total() : longVal(workingPayload.get("total"), 0L);
        long remaining = Math.max(0L, total - ctx.paidAmount());
        workingPayload.put("total", total);
        workingPayload.put("paidAmount", ctx.paidAmount());
        workingPayload.put("remaining", remaining);

        boolean effectivePaidResend = logEntry.isPaidResend() || remaining <= 0L;
        PaymentQRService.Transfer transfer = null;
        if (!effectivePaidResend && remaining > 0L && invoiceCtx != null && paymentQRService != null) {
            try {
                transfer = paymentQRService.transfer(
                    logEntry.getInvoiceId(),
                    invoiceCtx.getLifecycle(),
                    snapshot,
                    invoiceCtx.getPaymentReference(),
                    BigDecimal.valueOf(remaining)
                );
            } catch (RuntimeException ex) {
                log.warn("Failed generating VietQR for UC51 dispatch {}: {}", dispatchId, ex.getMessage());
            }
        }

        String publicPaymentUrl = workingPayload.get("publicPaymentUrl") != null
            ? workingPayload.get("publicPaymentUrl").toString()
            : null;
        String frontendOrigin = authProperties != null ? authProperties.frontendOrigin() : "";
        String customerName = customer != null ? customer.getFullName() : null;

        FormattedDispatchContent formatted = InvoiceDispatchContentFormatter.format(
            logEntry.getInvoiceId(),
            customerName,
            workingPayload,
            logEntry.getCustomMessage(),
            effectivePaidResend,
            transfer,
            frontendOrigin,
            publicPaymentUrl
        );

        List<String> selected = logEntry.getSelectedChannels() == null ? List.of() : logEntry.getSelectedChannels();
        Map<String, String> channelStates = new LinkedHashMap<>(
            logEntry.getChannelStates() == null ? Map.of() : logEntry.getChannelStates()
        );

        UUID createdNotificationId = logEntry.getNotificationId();
        int succeededCount = 0;
        int failedCount = 0;
        StringBuilder errors = new StringBuilder();

        if (selected.contains(InvoiceDispatchServiceImpl.CHANNEL_IN_APP)) {
            if (ChannelStatus.SUCCEEDED.name().equals(channelStates.get(InvoiceDispatchServiceImpl.CHANNEL_IN_APP))) {
                succeededCount++;
            } else {
                try {
                    createdNotificationId = deliverInApp(logEntry, customer, formatted);
                    channelStates.put(InvoiceDispatchServiceImpl.CHANNEL_IN_APP, ChannelStatus.SUCCEEDED.name());
                    succeededCount++;
                } catch (RuntimeException ex) {
                    log.warn("UC51 IN_APP delivery failed for dispatch {}: {}", dispatchId, ex.getMessage());
                    channelStates.put(InvoiceDispatchServiceImpl.CHANNEL_IN_APP, ChannelStatus.FAILED.name());
                    failedCount++;
                    appendError(errors, "IN_APP", ex);
                }
            }
        }

        if (selected.contains(InvoiceDispatchServiceImpl.CHANNEL_EMAIL)) {
            if (ChannelStatus.SUCCEEDED.name().equals(channelStates.get(InvoiceDispatchServiceImpl.CHANNEL_EMAIL))) {
                succeededCount++;
            } else {
                try {
                    deliverEmail(customer, formatted);
                    channelStates.put(InvoiceDispatchServiceImpl.CHANNEL_EMAIL, ChannelStatus.SUCCEEDED.name());
                    succeededCount++;
                } catch (RuntimeException ex) {
                    log.warn("UC51 EMAIL delivery failed for dispatch {}: {}", dispatchId, ex.getMessage());
                    channelStates.put(InvoiceDispatchServiceImpl.CHANNEL_EMAIL, ChannelStatus.FAILED.name());
                    failedCount++;
                    appendError(errors, "EMAIL", ex);
                }
            }
        }

        final UUID finalNotificationId = createdNotificationId;
        final int finalSucceeded = succeededCount;
        final int finalFailed = failedCount;
        final String finalError = errors.isEmpty() ? null : errors.toString();
        Instant now = clock.instant();

        requiresNewTx.executeWithoutResult(tx -> {
            var fresh = dispatchLogRepository.findById(dispatchId).orElse(null);
            if (fresh == null) {
                return;
            }
            if (finalNotificationId != null) {
                fresh.linkNotification(finalNotificationId);
            }
            int nextAttempt = fresh.getAttemptCount() + 1;
            Status nextStatus;
            Instant nextRetry = now;

            if (finalFailed == 0 && finalSucceeded > 0) {
                nextStatus = Status.SUCCEEDED;
            } else if (nextAttempt >= fresh.getMaxAttempts()) {
                nextStatus = finalSucceeded > 0 ? Status.PARTIAL_FAILED : Status.FAILED;
            } else {
                nextStatus = finalSucceeded > 0 ? Status.PARTIAL_FAILED : Status.PENDING;
                long backoffSeconds = RETRY_BACKOFF_SECONDS[Math.min(nextAttempt - 1, RETRY_BACKOFF_SECONDS.length - 1)];
                nextRetry = now.plusSeconds(backoffSeconds);
            }
            fresh.markAttemptOutcome(nextStatus, channelStates, nextAttempt, nextRetry, finalError, now);
        });
    }

    private UUID deliverInApp(InvoiceDispatchLog logEntry,
                              CustomerActiveChannelRow customer,
                              FormattedDispatchContent formatted) {
        if (customer == null || customer.getAccountId() == null
                || !AccountStatus.ACTIVE.name().equalsIgnoreCase(customer.getAccountStatus())) {
            throw new IllegalStateException("Khách thuê không có tài khoản ứng dụng đang hoạt động.");
        }
        Instant now = clock.instant();
        String eventKey = "INVOICE_SEND:" + logEntry.getId();

        return requiresNewTx.execute(status -> {
            List<NotificationEntities.Event> existing = entities.createQuery(
                "select e from PaymentNotification e where e.eventKey = :eventKey",
                NotificationEntities.Event.class
            ).setParameter("eventKey", eventKey).getResultList();

            NotificationEntities.Event event;
            if (existing.isEmpty()) {
                event = NotificationEntities.Event.of(
                    "NEW_INVOICE",
                    logEntry.getHostId(),
                    logEntry.getInvoiceId(),
                    eventKey,
                    formatted.title(),
                    formatted.plainBody(),
                    formatted.actionUrl(),
                    now
                );
                entities.persist(event);
                entities.flush();

                var receipt = new NotificationEntities.Receipt(
                    event, logEntry.getCustomerId(), customer.getAccountId(), now
                );
                entities.persist(receipt);
                entities.flush();

                OffsetDateTime ts = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
                entities.createNativeQuery("""
                    insert into notification_delivery_attempts(
                        receipt_id, attempt_no, channel, status, scheduled_at, delivered_at
                    ) values (?1, 1, 'IN_APP', 'SUCCEEDED', ?2, ?3)
                    """)
                    .setParameter(1, receipt.id())
                    .setParameter(2, ts)
                    .setParameter(3, ts)
                    .executeUpdate();
            } else {
                event = existing.getFirst();
            }
            return event.id();
        });
    }

    private void deliverEmail(CustomerActiveChannelRow customer, FormattedDispatchContent formatted) {
        if (customer == null || customer.getEmail() == null || customer.getEmail().isBlank()) {
            throw new IllegalStateException("Khách thuê không có địa chỉ email hợp lệ.");
        }
        emailSender.send(
            customer.getEmail().trim(),
            formatted.title(),
            formatted.htmlBody(),
            formatted.plainBody(),
            formatted.qrPngBase64()
        );
    }

    private InvoiceIssuanceService.Snapshot parseSnapshot(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return json.readValue(raw, InvoiceIssuanceService.Snapshot.class);
        } catch (RuntimeException ex) {
            log.warn("Failed parsing issued_snapshot in UC51 worker", ex);
            return null;
        }
    }

    private static long longVal(Object value, long fallback) {
        if (value instanceof Number n) return n.longValue();
        if (value != null) {
            try {
                return Long.parseLong(value.toString().trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private static void appendError(StringBuilder errors, String channel, RuntimeException ex) {
        if (!errors.isEmpty()) {
            errors.append("; ");
        }
        String msg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
        errors.append(channel).append(": ").append(msg);
    }

    private record DispatchContext(
        InvoiceDispatchLog dispatchLog,
        CustomerActiveChannelRow customer,
        IssuanceContext invoiceContext,
        long paidAmount
    ) {}
}
