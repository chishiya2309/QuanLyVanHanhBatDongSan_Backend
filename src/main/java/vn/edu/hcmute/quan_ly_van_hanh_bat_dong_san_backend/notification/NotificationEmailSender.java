package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.PasswordResetProperties;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
public class NotificationEmailSender {
    private static final long[] RETRY_BACKOFF_SECONDS = {300L, 900L, 3600L};
    private static final int MAX_RETRIES = 3;

    private final EntityManager entities;
    private final TransactionTemplate requiresNewTx;
    private final RestClient brevoClient;
    private final PasswordResetProperties.Brevo brevoSettings;
    private final String frontendOrigin;
    private final Clock clock;

    private record ClaimedEmailAttempt(UUID receiptId, int attemptNo, BigDecimal leaseEpoch,
                                       String recipientEmail, String title, String body, String actionUrl) {}

    public NotificationEmailSender(EntityManager entities,
                                   PlatformTransactionManager transactionManager,
                                   @Qualifier("brevoPasswordResetClient") RestClient brevoClient,
                                   PasswordResetProperties passwordResetProperties,
                                   AuthProperties authProperties,
                                   Clock clock) {
        this.entities = entities;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.brevoClient = brevoClient;
        this.brevoSettings = passwordResetProperties.brevo();
        this.frontendOrigin = authProperties.frontendOrigin();
        this.clock = clock;
    }

    @Scheduled(cron = "${app.notifications.email-dispatch-cron:*/10 * * * * *}")
    public void dispatchPendingEmails() {
        List<ClaimedEmailAttempt> claimed = requiresNewTx.execute(status -> {
            List<?> rows = entities.createNativeQuery("""
                with eligible as (
                    select a.receipt_id, a.attempt_no
                    from notification_delivery_attempts a
                    where a.channel = 'EMAIL'
                      and a.recipient_address is not null
                      and ((a.status = 'PENDING' and a.scheduled_at <= now())
                           or (a.status = 'RUNNING' and a.lease_until <= now()))
                    order by a.scheduled_at, a.receipt_id
                    limit 20
                    for update of a skip locked
                )
                update notification_delivery_attempts a
                set status = 'RUNNING', lease_until = now() + interval '2 minutes'
                from eligible e
                join notification_receipts r on r.id = e.receipt_id
                join notifications n on n.id = r.notification_id
                where a.receipt_id = e.receipt_id and a.attempt_no = e.attempt_no
                returning a.receipt_id, a.attempt_no, extract(epoch from a.lease_until),
                          a.recipient_address, n.title, n.body, n.action_url
                """, Tuple.class).getResultList();
            return rows.stream().map(v -> {
                Tuple t = (Tuple) v;
                return new ClaimedEmailAttempt(
                    t.get(0, UUID.class),
                    t.get(1, Integer.class),
                    t.get(2, BigDecimal.class),
                    t.get(3, String.class),
                    t.get(4, String.class),
                    t.get(5, String.class),
                    t.get(6, String.class)
                );
            }).toList();
        });

        if (claimed == null || claimed.isEmpty()) {
            return;
        }

        for (ClaimedEmailAttempt attempt : claimed) {
            try {
                sendViaBrevo(attempt);
                markSucceeded(attempt);
            } catch (RuntimeException ex) {
                log.warn("Email delivery failed for receipt {} attempt {}: {}",
                    attempt.receiptId(), attempt.attemptNo(), ex.getMessage());
                markFailedAndScheduleRetry(attempt, ex.getMessage());
            }
        }
    }

    private void sendViaBrevo(ClaimedEmailAttempt attempt) {
        if (brevoSettings.apiKey() == null || brevoSettings.apiKey().isBlank()
                || brevoSettings.senderEmail() == null || brevoSettings.senderEmail().isBlank()) {
            throw new IllegalStateException("Brevo credentials and sender must be configured");
        }
        String fullUrl = (frontendOrigin == null ? "" : frontendOrigin.replaceAll("/+$", ""))
            + (attempt.actionUrl() == null ? "" : attempt.actionUrl());
        String ctaHtml = (attempt.actionUrl() == null || attempt.actionUrl().isBlank()) ? ""
            : "<p style=\"margin-top:20px;\"><a href=\"" + HtmlUtils.htmlEscape(fullUrl)
                + "\" style=\"background:#1d4ed8;color:#ffffff;padding:10px 18px;text-decoration:none;border-radius:6px;display:inline-block;\">Xem chi tiết</a></p>";
        String htmlContent = """
            <div style="font-family:Arial,sans-serif;line-height:1.6;color:#1f2937;max-width:600px;margin:0 auto;">
              <h2 style="color:#1d4ed8;">%s</h2>
              <p>%s</p>
              %s
            </div>
            """.formatted(
                HtmlUtils.htmlEscape(attempt.title()),
                HtmlUtils.htmlEscape(attempt.body()),
                ctaHtml
            );

        var payload = new BrevoEmailPayload(
            Map.of("email", brevoSettings.senderEmail(), "name", brevoSettings.senderName()),
            List.of(Map.of("email", attempt.recipientEmail())),
            attempt.title(),
            htmlContent,
            attempt.body()
        );
        var response = brevoClient.post()
            .uri("/v3/smtp/email")
            .header("api-key", brevoSettings.apiKey())
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON)
            .body(payload)
            .retrieve()
            .toBodilessEntity();
        if (response.getStatusCode().value() != 201) {
            throw new IllegalStateException("Unexpected Brevo response status: " + response.getStatusCode().value());
        }
    }

    private void markSucceeded(ClaimedEmailAttempt attempt) {
        Instant now = clock.instant();
        OffsetDateTime ts = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        requiresNewTx.executeWithoutResult(status -> entities.createNativeQuery("""
            update notification_delivery_attempts
            set status = 'SUCCEEDED', lease_until = null, delivered_at = ?1, error_reason = null
            where receipt_id = ?2 and attempt_no = ?3 and status = 'RUNNING'
              and extract(epoch from lease_until) = ?4
            """)
            .setParameter(1, ts)
            .setParameter(2, attempt.receiptId())
            .setParameter(3, attempt.attemptNo())
            .setParameter(4, attempt.leaseEpoch())
            .executeUpdate());
    }

    private void markFailedAndScheduleRetry(ClaimedEmailAttempt attempt, String rawError) {
        String safeError = rawError == null ? "Unknown email error"
            : (rawError.length() > 500 ? rawError.substring(0, 500) : rawError);
        Instant now = clock.instant();
        requiresNewTx.executeWithoutResult(status -> {
            int updated = entities.createNativeQuery("""
                update notification_delivery_attempts
                set status = 'FAILED', lease_until = null, error_reason = ?1
                where receipt_id = ?2 and attempt_no = ?3 and status = 'RUNNING'
                  and extract(epoch from lease_until) = ?4
                """)
                .setParameter(1, safeError)
                .setParameter(2, attempt.receiptId())
                .setParameter(3, attempt.attemptNo())
                .setParameter(4, attempt.leaseEpoch())
                .executeUpdate();
            if (updated == 0) {
                return;
            }
            Number failedCount = (Number) entities.createNativeQuery("""
                select count(*) from notification_delivery_attempts
                where receipt_id = ?1 and channel = 'EMAIL' and status = 'FAILED'
                """).setParameter(1, attempt.receiptId()).getSingleResult();
            int failures = failedCount == null ? 1 : failedCount.intValue();
            if (failures <= MAX_RETRIES) {
                long delaySeconds = RETRY_BACKOFF_SECONDS[Math.min(failures - 1, RETRY_BACKOFF_SECONDS.length - 1)];
                Number maxAttempt = (Number) entities.createNativeQuery("""
                    select coalesce(max(attempt_no), 0) from notification_delivery_attempts
                    where receipt_id = ?1
                    """).setParameter(1, attempt.receiptId()).getSingleResult();
                OffsetDateTime nextAt = OffsetDateTime.ofInstant(now.plusSeconds(delaySeconds), ZoneOffset.UTC);
                entities.createNativeQuery("""
                    insert into notification_delivery_attempts(
                        receipt_id, attempt_no, channel, status, scheduled_at, recipient_address
                    ) values (?1, ?2, 'EMAIL', 'PENDING', ?3, ?4)
                    """)
                    .setParameter(1, attempt.receiptId())
                    .setParameter(2, (maxAttempt == null ? 0 : maxAttempt.intValue()) + 1)
                    .setParameter(3, nextAt)
                    .setParameter(4, attempt.recipientEmail())
                    .executeUpdate();
            }
        });
    }

    private record BrevoEmailPayload(Map<String, String> sender, List<Map<String, String>> to,
                                     String subject, String htmlContent, String textContent) {
        @Override
        public String toString() {
            return "BrevoEmailPayload[redacted]";
        }
    }
}
