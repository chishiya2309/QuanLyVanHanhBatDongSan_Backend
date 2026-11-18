package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.invoice;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;

import java.time.LocalDate;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.*;

@Repository
@RequiredArgsConstructor
class InvoiceStore {
    private final JdbcTemplate jdbc;

    private static final String CONTEXT = """
        from billing_periods p
        join room_tenancies t on t.id=p.tenancy_id
        join contracts c on c.id=t.rental_contract_id
        join customers customer on customer.id=c.customer_id and customer.host_id=c.host_id
        join rooms r on r.id=t.room_id
        join floors f on f.id=r.floor_id
        join buildings b on b.id=f.building_id
        join areas a on a.id=b.area_id and a.host_id=c.host_id
        """;
    private static final String INVOICE = " join invoices i on i.period_id=p.id ";
    private static final String DATA = """
        i.id, i.period_id, i.number, i.due_date, i.issued_at, i.lifecycle, i.payment_reference,
        p.from_date, p.to_date, r.id as room_id,
        r.code as room_code, b.id as building_id, b.name as building_name, customer.full_name as customer_name
        """;
    private static final String TOTAL = "(i.issued_snapshot->>'total')::numeric";
    private static final String PAID = "pay.paid";
    private static final String STATUS = """
        case when i.issued_snapshot is null then null
             when pay.paid >= %s then 'PAID'
             when pay.paid = 0 then 'UNPAID'
             else 'PARTIALLY_PAID' end
        """.formatted(TOTAL);
    private static final String OVERDUE = "coalesce(i.due_date < ? and " + TOTAL + " > " + PAID + ", false)";
    private static final String BALANCE = """
        left join lateral (
            select coalesce(sum(amount) filter (where status='CONFIRMED'),0) as paid
            from payments where invoice_id=i.id and host_id=c.host_id
        ) pay on true
        """;

    Map<String, Object> lockPeriod(UUID period, UUID host) {
        return period(period, host, true);
    }

    Map<String, Object> period(UUID period, UUID host, boolean lock) {
        return first(jdbc.queryForList("""
            select p.id, p.status, t.room_id, t.rent, p.from_date, p.to_date, p.cycle_start, p.cycle_end
            """ + CONTEXT + " where p.id=? and c.host_id=?" + (lock ? " for update of p" : ""), period, host));
    }

    UUID scopedPeriod(UUID invoice, UUID host) {
        return jdbc.query("select p.id " + CONTEXT + INVOICE + " where i.id=? and c.host_id=?",
            (r, n) -> r.getObject(1, UUID.class), invoice, host).stream().findFirst().orElse(null);
    }

    UUID findByPeriod(UUID periodId) {
        return jdbc.queryForList("select id from invoices where period_id=?", UUID.class, periodId)
            .stream().findFirst().orElse(null);
    }

    void createDraft(UUID id, UUID periodId, String number) {
        jdbc.update("insert into invoices(id,period_id,lifecycle,number) values(?,?,'DRAFT',?)", id, periodId, number);
    }

    String lockLifecycle(UUID invoiceId) {
        return jdbc.queryForObject("select lifecycle from invoices where id=? for update", String.class, invoiceId);
    }

    String bankBin(String bankCode) {
        return jdbc.queryForObject("select bin from supported_banks where bank_code=?", String.class, bankCode);
    }

    void issue(UUID id, UUID periodId, String number, LocalDate due, String reference, String snapshot, Instant at) {
        jdbc.update("""
            update invoices set number=coalesce(number,?), due_date=?, payment_reference=?, issued_snapshot=?::jsonb,
                issued_at=?, lifecycle='ISSUED', version=version+1 where id=?
            """, number, due, reference, snapshot, Timestamp.from(at), id);
        jdbc.update("update billing_periods set status='SEALED', version=version+1 where id=?", periodId);
    }

    boolean exists(UUID invoice) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from invoices where id=?)",
            Boolean.class, invoice));
    }

    Map<String, Object> detail(UUID invoice, Actor actor) {
        var args = new ArrayList<Object>(List.of(actor.hostId(), invoice));
        return first(jdbc.queryForList("select " + DATA + ", i.issued_snapshot::text as snapshot " + CONTEXT + INVOICE
            + " where c.host_id=? and i.id=?" + scope(actor, args, false), args.toArray()));
    }

    List<Map<String, Object>> payments(UUID invoice, Actor actor) {
        var args = new ArrayList<Object>(List.of(actor.hostId(), invoice));
        return jdbc.queryForList("""
            select pay.id, pay.paid_at, pay.amount, pay.method, pay.status, entry.id as receipt_id
            """ + CONTEXT + INVOICE + """
            join payments pay on pay.invoice_id=i.id and pay.host_id=c.host_id
            left join cash_entries entry on entry.id=pay.cash_entry_id and entry.host_id=c.host_id
            where c.host_id=? and i.id=?
            """ + scope(actor, args, true) + " order by pay.paid_at desc,pay.id", args.toArray());
    }

    List<Map<String, Object>> list(Actor actor, InvoiceController.Filters filters, LocalDate today, long offset) {
        var args = new ArrayList<Object>(List.of(today, actor.hostId()));
        StringBuilder where = new StringBuilder(" where c.host_id=?").append(scope(actor, args, true));
        if (actor.customerId() == null) {
            filter(where, args, "b.id=?", filters.buildingId());
            filter(where, args, "r.id=?", filters.roomId());
            filter(where, args, "p.from_date >= ?", filters.month() == null ? null : filters.month().atDay(1));
            filter(where, args, "p.from_date < ?", filters.month() == null ? null : filters.month().plusMonths(1).atDay(1));
            filter(where, args, "i.lifecycle=?", filters.lifecycle() == null ? null : filters.lifecycle().name());
            filter(where, args, "(" + STATUS + ")=?", filters.paymentStatus() == null ? null : filters.paymentStatus().name());
            if (filters.overdue() != null) {
                where.append(" and ").append(OVERDUE).append("=?");
                args.add(today);
                args.add(filters.overdue());
            }
            if (filters.q() != null && !filters.q().isBlank()) {
                where.append(" and strpos(lower(concat_ws(' ',i.number,customer.full_name,i.payment_reference)),lower(?))>0");
                args.add(filters.q().strip());
            }
        }
        args.add(offset);
        return jdbc.queryForList("select " + DATA
            + "," + TOTAL + " as total," + PAID + " as paid_amount, case when i.issued_snapshot is not null then greatest("
            + TOTAL + "-" + PAID + ",0) end as remaining," + STATUS + " as payment_status,"
            + OVERDUE + " as is_overdue " + CONTEXT + INVOICE + BALANCE + where
            + " order by p.from_date desc,i.id limit 21 offset ?", args.toArray());
    }

    List<Map<String, Object>> locations(UUID host) {
        return jdbc.queryForList("select distinct b.id as building_id, b.name as building_name,"
            + " r.id as room_id,r.code as room_code " + CONTEXT + INVOICE
            + " where c.host_id=? order by b.name,r.code,r.id", host);
    }

    private String scope(Actor actor, List<Object> args, boolean issuedOnly) {
        if (actor.customerId() == null) return "";
        args.add(actor.customerId());
        return " and c.customer_id=?" + (issuedOnly ? " and i.lifecycle='ISSUED'" : "");
    }

    private void filter(StringBuilder where, List<Object> args, String sql, Object value) {
        if (value == null) return;
        where.append(" and ").append(sql);
        args.add(value);
    }

    private Map<String, Object> first(List<Map<String, Object>> rows) {
        return rows.isEmpty() ? null : rows.getFirst();
    }
}
