package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentNotifications {
    private static final int PAGE_SIZE = 20;
    private final EntityManager entities;
    private final TransactionTemplate transactions;
    private final ProvisionalAccess access;

    public record Item(UUID receiptId, String type, String title, String body, Instant createdAt) {}
    public record Page(List<Item> items, int page, boolean hasNext) {}
    private record Attempt(UUID receiptId, int number, BigDecimal leaseEpoch) {}

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID enqueue(UUID payment, UUID customer, String invoiceNumber, long amount, long remaining, Instant now) {
        String body = "Đã nhận " + amount + " VND cho hóa đơn " + invoiceNumber + ". "
            + (remaining == 0 ? "Hóa đơn đã tất toán." : "Số dư còn lại là " + remaining + " VND.");
        var notification = new NotificationEntities.Event(payment, body, now);
        var receipt = new NotificationEntities.Receipt(notification, customer);
        entities.persist(notification);
        entities.persist(receipt);
        entities.flush();
        entities.createNativeQuery("""
            insert into notification_delivery_attempts(receipt_id,attempt_no,channel,status,scheduled_at)
            values (?1,1,'IN_APP','PENDING',?2)
            """).setParameter(1, receipt.id()).setParameter(2, OffsetDateTime.ofInstant(now, ZoneOffset.UTC)).executeUpdate();
        return receipt.id();
    }

    @Transactional(readOnly = true)
    public Page inbox(int page) {
        var customer = access.require(AccountRole.CUSTOMER);
        var items = entities.createQuery("""
            select r.id as receipt, n.type as kind, n.title as title, n.body as body, n.createdAt as created
            from PaymentNotificationReceipt r join r.notification n
            where r.customerId=:customer and r.deliveredAt is not null
                and exists (select c.id from Customer c where c.id=r.customerId and c.account.id=:account and c.host.id=:host)
            order by r.deliveredAt desc,r.id desc
            """, Tuple.class).setParameter("customer", customer.customerId())
            .setParameter("account", customer.accountId()).setParameter("host", customer.hostId())
            .setFirstResult((int) Math.min((long) page * PAGE_SIZE, Integer.MAX_VALUE))
            .setMaxResults(PAGE_SIZE + 1).getResultList();
        return new Page(items.stream().limit(PAGE_SIZE)
            .map(row -> new Item(row.get("receipt", UUID.class), row.get("kind", String.class),
                row.get("title", String.class), row.get("body", String.class), row.get("created", Instant.class)))
            .toList(), page, items.size() > PAGE_SIZE);
    }

    @Scheduled(cron = "${app.notifications.in-app-cron:*/2 * * * * *}")
    public void dispatchPending() {
        List<?> rows = transactions.execute(status -> entities.createNativeQuery("""
            with eligible as (
                select a.receipt_id,a.attempt_no from notification_delivery_attempts a
                join notification_receipts r on r.id=a.receipt_id
                left join customers c on c.id=r.customer_id
                where a.channel='IN_APP' and coalesce(r.account_id, c.account_id) is not null and r.delivered_at is null
                    and ((a.status='PENDING' and a.scheduled_at<=now())
                        or (a.status='RUNNING' and a.lease_until<=now()))
                order by a.scheduled_at,a.receipt_id limit 20 for update of a skip locked
            )
            update notification_delivery_attempts a set status='RUNNING',lease_until=now()+interval '1 minute'
            from eligible e where a.receipt_id=e.receipt_id and a.attempt_no=e.attempt_no
            returning a.receipt_id,a.attempt_no,extract(epoch from a.lease_until)
            """, Tuple.class).getResultList());
        for (Object value : rows) {
            Tuple row = (Tuple) value;
            var claim = new Attempt(row.get(0, UUID.class), row.get(1, Integer.class), row.get(2, BigDecimal.class));
            try {
                transactions.executeWithoutResult(status -> deliver(claim));
            } catch (RuntimeException failure) {
                log.warn("In-app delivery failed for receipt {}", claim.receiptId(), failure);
                transactions.executeWithoutResult(status -> retry(claim));
            }
        }
    }

    private void deliver(Attempt claim) {
        boolean linked = (Boolean) entities.createNativeQuery("""
            select exists(select 1 from notification_receipts r left join customers c on c.id=r.customer_id
                where r.id=?1 and coalesce(r.account_id, c.account_id) is not null)
            """).setParameter(1, claim.receiptId()).getSingleResult();
        if (!linked) {
            retry(claim);
            return;
        }
        if (finish(claim, "SUCCEEDED") != 0) {
            entities.createQuery("""
                update PaymentNotificationReceipt r set r.deliveredAt=:deliveredAt
                where r.id=:receipt and r.deliveredAt is null
                """).setParameter("deliveredAt", Instant.now()).setParameter("receipt", claim.receiptId()).executeUpdate();
        }
    }

    private void retry(Attempt claim) {
        if (finish(claim, "FAILED") != 0) {
            entities.createNativeQuery("""
                insert into notification_delivery_attempts(receipt_id,attempt_no,channel,status,scheduled_at)
                values (?1,?2,'IN_APP','PENDING',now()+interval '30 seconds')
                """).setParameter(1, claim.receiptId()).setParameter(2, claim.number() + 1).executeUpdate();
        }
    }

    private int finish(Attempt claim, String status) {
        return entities.createNativeQuery("""
            update notification_delivery_attempts set status=?1,lease_until=null
            where receipt_id=?2 and attempt_no=?3 and status='RUNNING' and extract(epoch from lease_until)=?4
            """).setParameter(1, status).setParameter(2, claim.receiptId()).setParameter(3, claim.number())
            .setParameter(4, claim.leaseEpoch()).executeUpdate();
    }
}
