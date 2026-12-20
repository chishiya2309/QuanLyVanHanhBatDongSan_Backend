package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.TestPostgres;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.PasswordResetProperties;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

@org.springframework.test.annotation.DirtiesContext
@SpringBootTest(properties = {
    "spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
    "spring.datasource.driver-class-name=org.postgresql.Driver",
    "app.notifications.email-dispatch-cron=-", "app.notifications.in-app-cron=-",
    "app.notifications.daily-reminder-cron=-"
})
class NotificationDeliveryIntegrationTest {
    private static final Instant NOW = Instant.parse("2024-01-01T00:00:00Z");
    private static final String EMAIL = "customer@example.com";
    private final UUID host = UUID.randomUUID();
    private final UUID customer = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();
    private UUID account;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        TestPostgres.configure(registry, "NOTIFICATION");
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired NotificationQueueStore queue;
    @Autowired NotificationHistoryStore history;
    @Autowired NotificationInboxStore inbox;
    @Autowired PaymentNotifications payments;
    @Autowired TransactionTemplate tx;
    @Autowired PlatformTransactionManager manager;
    @Autowired EntityManager entities;
    @Autowired AuthProperties auth;

    @BeforeEach
    void fixture() {
        jdbc.execute("truncate table accounts cascade");
        jdbc.update("""
            insert into hosts(id,account_id,business_name,business_phone,business_email)
            values(?,?,'Host','+84901234567','host@example.com')
            """, host, createAccount("HOST"));
        account = createAccount("CUSTOMER");
        jdbc.update("insert into customers(id,host_id,account_id,full_name) values(?,?,?,'Customer')",
            customer, host, account);
    }

    private UUID createAccount(String role) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            insert into accounts(id,login_name,login_name_norm,password_hash,role,status,created_at)
            values(?,?,?,'unused',?,'ACTIVE',now())
            """, id, id.toString(), id.toString(), role);
        return id;
    }

    private UUID enqueue() {
        var recipient = new NotificationQueueStore.ManualRecipientDispatch(customer, account, EMAIL, true, true);
        return tx.execute(status -> queue.enqueueManualNotification(host, "News", "Body", List.of(recipient), NOW));
    }

    @Test
    void ownershipDoesNotImplyActiveTenancyOrAnEmailAddress() {
        assertTrue(queue.hostOwnsCustomer(host, customer));
        assertFalse(queue.hostOwnsCustomer(other, customer));
        assertFalse(queue.hostOwnsBuilding(host, other));
        assertFalse(queue.hostOwnsRoom(host, other));
        assertNull(queue.findCustomerContact(null));
        assertNull(queue.findCustomerContact(other));
        assertEquals(new NotificationQueueStore.CustomerContact(account, null, "Customer"),
            queue.findCustomerContact(customer));
        LocalDate date = LocalDate.of(2024, 1, 1);
        assertTrue(queue.findActiveRecipientsForCustomer(host, customer).isEmpty());
        assertTrue(queue.findActiveRecipientsForRoom(host, other, date).isEmpty());
        assertTrue(queue.findActiveRecipientsForBuilding(host, other, date).isEmpty());
        assertTrue(queue.findActiveRecipientsForAllCustomers(host).isEmpty());
        assertEquals(0, queue.countByInvoiceAndType(other, "NEW_INVOICE"));
    }

    @Test
    void historyFiltersByHostAndExclusiveEndAndCountsRecipientsOnceAcrossChannels() {
        UUID id = enqueue();
        assertEquals(1, history.countHistory(host, NOW, NOW.plusSeconds(1), "MANUAL", customer, "%news%"));
        assertEquals(0, history.countHistory(host, null, NOW, null, null, null));
        assertEquals(0, history.countHistory(other, null, null, null, null, null));
        var page = history.findHistoryPage(host, null, null, null, null, null, 1, 0);
        assertEquals(List.of(history.findNotificationByIdAndHost(id, host).orElseThrow()), page);
        assertTrue(history.findNotificationByIdAndHost(id, other).isEmpty());
        assertTrue(history.findHistoryPage(host, null, null, null, null, null, 1, 1).isEmpty());
        assertTrue(history.loadDeliveryStats(List.of()).isEmpty());
        var stats = history.loadDeliveryStats(List.of(id)).get(id);
        assertEquals(1, stats.recipientCount());
        assertEquals("EMAIL,IN_APP", stats.channelsCsv());
        assertTrue(stats.hasInProgress());
        assertFalse(stats.hasFailed());
    }

    @Test
    void receiptBecomesVisibleOnlyAfterDeliveryAndReadingIsIdempotent() {
        UUID id = enqueue();
        assertEquals(0, inbox.countUnread(account));
        payments.dispatchPending();
        payments.dispatchPending();
        assertEquals(1, inbox.countUnread(account));
        var receipt = inbox.findInboxPage(account, true, 1, 0).getFirst();
        assertEquals(id, receipt.notificationId());
        UUID rid = receipt.receiptId();
        assertTrue(inbox.findReceiptByIdAndAccountId(rid, other).isEmpty());
        tx.executeWithoutResult(status -> {
            assertEquals(0, inbox.markReadIfUnread(rid, other, NOW));
            assertEquals(1, inbox.markReadIfUnread(rid, account, NOW));
            assertEquals(0, inbox.markReadIfUnread(rid, account, NOW.plusSeconds(1)));
        });
        assertEquals(NOW, inbox.findReceiptByIdAndAccountId(rid, account).orElseThrow().readAt());
        assertTrue(inbox.findInboxPage(account, true, 10, 0).isEmpty());
        assertEquals(1, inbox.countInbox(account, false));
        enqueue();
        payments.dispatchPending();
        tx.executeWithoutResult(status -> {
            assertEquals(1, inbox.markAllRead(account, NOW));
            assertEquals(0, inbox.markAllRead(account, NOW));
        });
    }

    @Test
    void rollbackRemovesEventAndBothAttemptsWhileIndependentDeliverySurvives() {
        tx.executeWithoutResult(status -> {
            queue.enqueueInCurrentTx("MANUAL", host, null, customer, account, EMAIL, "rollback",
                "News", "Body", "/news", true, true, NOW);
            assertTrue(queue.existsByEventKey("rollback"));
            status.setRollbackOnly();
        });
        assertFalse(queue.existsByEventKey("rollback"));
        assertTrue(queue.enqueueIsolated("MANUAL", host, null, customer, account, EMAIL, "independent",
            "News", "Body", "/news", true, true, NOW));
        assertTrue(queue.existsByEventKeyOrPaymentId("independent", other));
        assertEquals(2, jdbc.queryForObject("select count(*) from notification_delivery_attempts", Integer.class));
    }

    @Test
    void failedEmailStopsAfterThreeRetriesAndOnlyOwnerCanLockForManualRetry() {
        UUID id = enqueue();
        var builder = RestClient.builder().baseUrl("https://mail.example.test");
        var server = MockRestServiceServer.bindTo(builder).build();
        String endpoint = "https://mail.example.test/v3/smtp/email";
        for (int i = 0; i < 4; i++) {
            server.expect(requestTo(endpoint)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        }
        server.expect(requestTo(endpoint)).andRespond(withStatus(HttpStatus.CREATED));
        var settings = new PasswordResetProperties.Brevo("fake", "sender@example.com", null, null, null, null);
        var sender = new NotificationEmailSender(entities, manager, builder.build(),
            new PasswordResetProperties(null, settings), auth, Clock.fixed(NOW, ZoneOffset.UTC));
        // Fixed timestamps are in the past, so PostgreSQL can claim each retry immediately.
        for (int i = 0; i < 5; i++) {
            sender.dispatchPendingEmails();
        }
        var attempts = history.findRecipientAttempts(id).stream().filter(a -> "EMAIL".equals(a.channel())).toList();
        assertEquals(4, attempts.size());
        assertTrue(attempts.stream().allMatch(a -> "FAILED".equals(a.status())));
        UUID attempt = attempts.getLast().attemptId();
        tx.executeWithoutResult(status -> {
            assertTrue(history.lockAttemptForHost(attempt, other).isEmpty());
            assertEquals("FAILED", history.lockAttemptForHost(attempt, host).orElseThrow().status());
            assertEquals(1, history.resetAttemptInPlaceForRetry(attempt, NOW));
        });
        sender.dispatchPendingEmails();
        server.verify();
        var retried = history.findRecipientAttempts(id).getLast();
        assertEquals(attempt, retried.attemptId());
        assertEquals(1, retried.manualRetryCount());
        assertEquals("SUCCEEDED", retried.status());
        assertNull(retried.errorReason());
    }
}
