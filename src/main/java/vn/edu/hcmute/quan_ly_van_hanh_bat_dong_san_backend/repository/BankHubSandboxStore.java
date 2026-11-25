package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class BankHubSandboxStore {
    private final JdbcTemplate jdbc;

    public UUID company(UUID host) {
        return jdbc.query("select company_xid from bankhub_companies where host_id=? and mode='SANDBOX'",
                (rs, row) -> rs.getObject(1, UUID.class), host).stream().findFirst().orElse(null);
    }

    public void receive(Webhook event) {
        jdbc.update("""
                insert into bankhub_sandbox_webhooks(xid,event_type,token_xid,account_xid,account_type,occurred_at)
                values(?,?,?,?,?,?) on conflict (xid) do nothing
                """, event.xid(), event.type(), event.token(), event.account(), event.accountType(), timestamp(event.time()));
    }

    public List<Webhook> pending() {
        return jdbc.query("""
                select xid,event_type,token_xid,account_xid,account_type,occurred_at
                from bankhub_sandbox_webhooks where outcome is null and next_attempt_at <= now()
                order by next_attempt_at,received_at limit 20
                """, (rs, n) -> new Webhook(rs.getObject(1, UUID.class), rs.getString(2), rs.getObject(3, UUID.class),
                rs.getObject(4, UUID.class), rs.getString(5), rs.getTimestamp(6).toInstant()));
    }

    public void finish(UUID xid, String outcome) {
        jdbc.update("update bankhub_sandbox_webhooks set outcome=? where xid=? and outcome is null", outcome, xid);
    }

    public void defer(UUID xid) {
        jdbc.update("""
                update bankhub_sandbox_webhooks set attempts=attempts+1,
                next_attempt_at=now()+make_interval(secs => least(300, 5 * (attempts+1))),
                outcome=case when attempts >= 23 then 'REVIEW_REQUIRED' else null end
                where xid=? and outcome is null
                """, xid);
    }

    public void receive(Transfer event, UUID source, String decision) {
        jdbc.update("""
                insert into bankhub_sandbox_ipn(account_xid,transaction_id,source_id,occurred_at,direction,amount,payment_code,decision)
                values(?,?,?,?,?,?,?,?) on conflict (account_xid,transaction_id) do nothing
                """, event.account(), event.id(), source, timestamp(event.time()), event.direction(), event.amount(),
                event.paymentCode(), decision);
    }

    public void historyReview(UUID source) {
        jdbc.update("insert into bankhub_sandbox_history_review(source_id) values(?) on conflict do nothing", source);
    }

    public void historyRecovered(UUID source) {
        jdbc.update("delete from bankhub_sandbox_history_review where source_id=?", source);
    }

    public boolean needsReview(UUID source) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from bankhub_sandbox_history_review where source_id=?)
                or exists(select 1 from bankhub_sandbox_webhooks w join automatic_payment_sessions s
                on s.bankhub_token_xid=w.token_xid where s.source_id=? and w.outcome in ('REVIEW_REQUIRED','ACCOUNT_MISMATCH'))
                """, Boolean.class, source, source));
    }

    private static Timestamp timestamp(Instant value) { return value == null ? null : Timestamp.from(value); }

    public record Webhook(UUID xid, String type, UUID token, UUID account, String accountType, Instant time) {}
    public record Transfer(UUID account, String id, String number, Instant time, String direction,
                           BigDecimal amount, String paymentCode) {}
}
