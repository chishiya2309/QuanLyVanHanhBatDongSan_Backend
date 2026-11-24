package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.InvoiceFilters;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class InvoiceStore {
    private final EntityManager entities;
    private final InvoiceRepository invoices;

    static final String CONTEXT = """
        from billing_periods p
        join room_tenancies t on t.id=p.tenancy_id
        join contracts c on c.id=t.rental_contract_id
        join customers customer on customer.id=c.customer_id and customer.host_id=c.host_id
        join rooms r on r.id=t.room_id
        join floors f on f.id=r.floor_id
        join buildings b on b.id=f.building_id
        join areas a on a.id=b.area_id and a.host_id=c.host_id
        """;
    static final String INVOICE = " join invoices i on i.period_id=p.id ";
    private static final String DATA = """
        i.id, i.period_id, i.number, i.due_date, i.issued_at, i.lifecycle, i.payment_reference,
        p.from_date, p.to_date, r.id as room_id,
        r.code as room_code, b.id as building_id, b.name as building_name, customer.full_name as customer_name
        """;
    private static final String TOTAL = "cast(i.issued_snapshot->>'total' as numeric)";
    private static final String PAID = "pay.paid";
    private static final String STATUS = """
        case when i.issued_snapshot is null then null
             when pay.paid >= %s then 'PAID'
             when pay.paid = 0 then 'UNPAID'
             else 'PARTIALLY_PAID' end
        """.formatted(TOTAL);
    private static final String OVERDUE = "coalesce(i.due_date < :today and " + TOTAL + " > " + PAID + ", false)";
    static final String BALANCE = """
        left join lateral (
            select coalesce(sum(amount) filter (where status='CONFIRMED'),0) as paid
            from payments where invoice_id=i.id and host_id=c.host_id
        ) pay on true
        """;

    public Map<String, Object> lockPeriod(UUID period, UUID host) {
        return period(period, host, true);
    }

    public Map<String, Object> period(UUID period, UUID host, boolean lock) {
        return first(rows("""
            select p.id, p.status, t.room_id, t.rent, p.from_date, p.to_date, p.cycle_start, p.cycle_end
            """ + CONTEXT + " where p.id=:period and c.host_id=:host" + (lock ? " for update of p" : ""),
            Map.of("period", period, "host", host)));
    }

    public UUID scopedPeriod(UUID invoice, UUID host) {
        return invoices.scopedPeriod(invoice, host).orElse(null);
    }

    public UUID findByPeriod(UUID periodId) {
        return invoices.findIdByPeriod(periodId).orElse(null);
    }

    public void createDraft(UUID id, UUID periodId, String number) {
        invoices.createDraft(id, periodId, number);
    }

    public String lockLifecycle(UUID invoiceId) {
        return (String) entities.createNativeQuery("select lifecycle from invoices where id=:id for update", String.class)
            .setParameter("id", invoiceId).getSingleResult();
    }

    public String bankBin(String bankCode) {
        return (String) entities.createNativeQuery("select bin from supported_banks where bank_code=:code", String.class)
            .setParameter("code", bankCode).getSingleResult();
    }

    public void issue(UUID id, UUID periodId, String number, LocalDate due, String reference, String snapshot, Instant at) {
        invoices.issue(id, number, due, reference, snapshot, at);
        invoices.sealPeriod(periodId);
    }

    public boolean exists(UUID invoice) {
        return invoices.existsById(invoice);
    }

    public Map<String, Object> detail(UUID invoice, Actor actor) {
        var args = new HashMap<String, Object>(Map.of("host", actor.hostId(), "invoice", invoice));
        return first(rows("select " + DATA + ", cast(i.issued_snapshot as text) as snapshot " + CONTEXT + INVOICE
            + " where c.host_id=:host and i.id=:invoice" + scope(actor, args, false), args));
    }

    public List<Map<String, Object>> payments(UUID invoice, Actor actor) {
        var args = new HashMap<String, Object>(Map.of("host", actor.hostId(), "invoice", invoice));
        return rows("""
            select pay.id, pay.paid_at, pay.amount, pay.method, pay.status, entry.id as receipt_id
            """ + CONTEXT + INVOICE + """
            join payments pay on pay.invoice_id=i.id and pay.host_id=c.host_id
            left join cash_entries entry on entry.payment_id=pay.id and entry.host_id=c.host_id
            where c.host_id=:host and i.id=:invoice
            """ + scope(actor, args, true) + " order by pay.paid_at desc,pay.id", args);
    }

    public List<Map<String, Object>> list(Actor actor, InvoiceFilters filters, LocalDate today, long offset) {
        var args = new HashMap<String, Object>(Map.of("today", today, "host", actor.hostId()));
        StringBuilder where = new StringBuilder(" where c.host_id=:host").append(scope(actor, args, true));
        if (actor.customerId() == null) {
            filter(where, args, "b.id=", "building", filters.buildingId());
            filter(where, args, "r.id=", "room", filters.roomId());
            filter(where, args, "p.from_date >= ", "monthStart", filters.month() == null ? null : filters.month().atDay(1));
            filter(where, args, "p.from_date < ", "monthEnd", filters.month() == null ? null : filters.month().plusMonths(1).atDay(1));
            filter(where, args, "i.lifecycle=", "lifecycle", filters.lifecycle() == null ? null : filters.lifecycle().name());
            filter(where, args, "(" + STATUS + ")=", "paymentStatus", filters.paymentStatus() == null ? null : filters.paymentStatus().name());
            if (filters.overdue() != null) {
                filter(where, args, OVERDUE + "=", "overdue", filters.overdue());
            }
            if (filters.q() != null && !filters.q().isBlank()) {
                where.append(" and strpos(lower(concat_ws(' ',i.number,customer.full_name,i.payment_reference)),lower(:search))>0");
                args.put("search", filters.q().strip());
            }
        }
        args.put("offset", offset);
        return rows("select " + DATA
            + "," + TOTAL + " as total," + PAID + " as paid_amount, case when i.issued_snapshot is not null then greatest("
            + TOTAL + "-" + PAID + ",0) end as remaining," + STATUS + " as payment_status,"
            + OVERDUE + " as is_overdue " + CONTEXT + INVOICE + BALANCE + where
            + " order by p.from_date desc,i.id limit 21 offset :offset", args);
    }

    public List<Map<String, Object>> locations(UUID host) {
        return rows("select distinct b.id as building_id, b.name as building_name,"
            + " r.id as room_id,r.code as room_code " + CONTEXT + INVOICE
            + " where c.host_id=:host order by b.name,r.code,r.id", Map.of("host", host));
    }

    private String scope(Actor actor, Map<String, Object> args, boolean issuedOnly) {
        if (actor.customerId() == null) return "";
        args.put("customer", actor.customerId());
        return " and c.customer_id=:customer" + (issuedOnly ? " and i.lifecycle='ISSUED'" : "");
    }

    private void filter(StringBuilder where, Map<String, Object> args, String sql, String parameter, Object value) {
        if (value == null) return;
        where.append(" and ").append(sql).append(':').append(parameter);
        args.put(parameter, value);
    }

    private List<Map<String, Object>> rows(String sql, Map<String, Object> args) {
        var query = entities.createNativeQuery(sql, Tuple.class);
        args.forEach(query::setParameter);
        List<?> results = query.getResultList();
        return results.stream().map(Tuple.class::cast).map(InvoiceStore::row).toList();
    }

    private static Map<String, Object> row(Tuple tuple) {
        var row = new LinkedHashMap<String, Object>();
        for (var column : tuple.getElements()) {
            // Preserve the date and timestamp values expected by existing invoice callers.
            Object value = tuple.get(column);
            Object mapped = switch (value) {
                case LocalDate date -> Date.valueOf(date);
                case OffsetDateTime timestamp -> Timestamp.from(timestamp.toInstant());
                case Instant timestamp -> Timestamp.from(timestamp);
                case LocalDateTime timestamp -> Timestamp.valueOf(timestamp);
                case null, default -> value;
            };
            row.put(column.getAlias(), mapped);
        }
        return row;
    }

    private Map<String, Object> first(List<Map<String, Object>> rows) {
        return rows.isEmpty() ? null : rows.getFirst();
    }
}
