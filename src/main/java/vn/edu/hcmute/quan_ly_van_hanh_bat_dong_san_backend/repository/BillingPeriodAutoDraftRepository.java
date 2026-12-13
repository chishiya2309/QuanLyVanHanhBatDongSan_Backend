package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class BillingPeriodAutoDraftRepository {
    private final EntityManager entities;

    public record ExistingPeriodInvoice(
            UUID periodId,
            UUID tenancyId,
            LocalDate fromDate,
            LocalDate toDate,
            LocalDate cycleStart,
            LocalDate cycleEnd,
            UUID invoiceId,
            String lifecycle
    ) {}

    public Map<UUID, List<ExistingPeriodInvoice>> findExistingPeriodsByTenancyIds(Collection<UUID> tenancyIds) {
        if (tenancyIds == null || tenancyIds.isEmpty()) {
            return Map.of();
        }
        List<Tuple> rows = entities.createNativeQuery("""
                select p.id as period_id,
                       p.tenancy_id as tenancy_id,
                       p.from_date as from_date,
                       p.to_date as to_date,
                       p.cycle_start as cycle_start,
                       p.cycle_end as cycle_end,
                       i.id as invoice_id,
                       i.lifecycle as lifecycle
                from billing_periods p
                left join invoices i on i.period_id = p.id
                where p.tenancy_id in (:tenancyIds)
                order by p.cycle_start asc, p.from_date asc
                """, Tuple.class)
                .setParameter("tenancyIds", tenancyIds)
                .getResultList();

        Map<UUID, List<ExistingPeriodInvoice>> grouped = new HashMap<>();
        for (Tuple row : rows) {
            UUID tenancyId = row.get("tenancy_id", UUID.class);
            ExistingPeriodInvoice entry = new ExistingPeriodInvoice(
                    row.get("period_id", UUID.class),
                    tenancyId,
                    toLocalDate(row.get("from_date")),
                    toLocalDate(row.get("to_date")),
                    toLocalDate(row.get("cycle_start")),
                    toLocalDate(row.get("cycle_end")),
                    row.get("invoice_id", UUID.class),
                    row.get("lifecycle", String.class)
            );
            grouped.computeIfAbsent(tenancyId, ignored -> new java.util.ArrayList<>()).add(entry);
        }
        return grouped;
    }

    public UUID findOrCreateOpenPeriod(
            UUID tenancyId,
            LocalDate fromDate,
            LocalDate toDate,
            LocalDate cycleStart,
            LocalDate cycleEnd
    ) {
        List<UUID> existing = entities.createNativeQuery("""
                select id from billing_periods
                where tenancy_id = :tenancyId and from_date = :fromDate and to_date = :toDate
                """, UUID.class)
                .setParameter("tenancyId", tenancyId)
                .setParameter("fromDate", fromDate)
                .setParameter("toDate", toDate)
                .getResultList();
        if (!existing.isEmpty()) {
            return registerMeters(existing.getFirst());
        }
        UUID periodId = UUID.randomUUID();
        entities.createNativeQuery("""
                insert into billing_periods(id, tenancy_id, from_date, to_date, cycle_start, cycle_end, status, version)
                values (:id, :tenancyId, :fromDate, :toDate, :cycleStart, :cycleEnd, 'OPEN', 0)
                """)
                .setParameter("id", periodId)
                .setParameter("tenancyId", tenancyId)
                .setParameter("fromDate", fromDate)
                .setParameter("toDate", toDate)
                .setParameter("cycleStart", cycleStart)
                .setParameter("cycleEnd", cycleEnd)
                .executeUpdate();
        return registerMeters(periodId);
    }

    private UUID registerMeters(UUID periodId) {
        entities.createNativeQuery("select ensure_draft_meter_requirements(:periodId)", Integer.class)
                .setParameter("periodId", periodId)
                .getSingleResult();
        return periodId;
    }

    private static LocalDate toLocalDate(Object value) {
        if (value == null) return null;
        if (value instanceof LocalDate ld) return ld;
        if (value instanceof Date d) return d.toLocalDate();
        return LocalDate.parse(value.toString());
    }
}
