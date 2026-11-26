package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class UsageRepository {
    private final JdbcTemplate jdbc;

    public record LockedPeriod(
        UUID periodId,
        String status,
        UUID tenancyId,
        UUID roomId,
        UUID hostId,
        LocalDate fromDate,
        LocalDate toDate,
        LocalDate cycleStart,
        LocalDate cycleEnd,
        long version
    ) {}

    public record ServiceConfigInfo(
        UUID roomServiceId,
        UUID roomId,
        UUID serviceId,
        String serviceName,
        String method,
        String unit,
        UUID hostId
    ) {}

    public Optional<LockedPeriod> lockPeriodForUpdate(UUID periodId) {
        var list = jdbc.query("""
            select p.id as period_id, p.status, p.tenancy_id, t.room_id, c.host_id,
                   p.from_date, p.to_date, p.cycle_start, p.cycle_end, p.version
            from billing_periods p
            join room_tenancies t on t.id = p.tenancy_id
            join contracts c on c.id = t.rental_contract_id
            where p.id = ?
            for update
            """, (r, n) -> new LockedPeriod(
                r.getObject("period_id", UUID.class),
                r.getString("status"),
                r.getObject("tenancy_id", UUID.class),
                r.getObject("room_id", UUID.class),
                r.getObject("host_id", UUID.class),
                r.getDate("from_date").toLocalDate(),
                r.getDate("to_date").toLocalDate(),
                r.getDate("cycle_start").toLocalDate(),
                r.getDate("cycle_end").toLocalDate(),
                r.getLong("version")
            ), periodId);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.getFirst());
    }

    public Optional<String> getInvoiceLifecycle(UUID periodId) {
        var list = jdbc.query("""
            select lifecycle from invoices where period_id = ?
            """, (r, n) -> r.getString("lifecycle"), periodId);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.getFirst());
    }

    public Optional<ServiceConfigInfo> getServiceConfigInfo(UUID roomServiceId) {
        var list = jdbc.query("""
            select rsc.id as room_service_id, rsc.room_id, cs.id as service_id, cs.name as service_name,
                   cs.method, cs.unit, cs.host_id
            from room_service_configs rsc
            join catalog_services cs on cs.id = rsc.service_id
            where rsc.id = ?
            """, (r, n) -> new ServiceConfigInfo(
                r.getObject("room_service_id", UUID.class),
                r.getObject("room_id", UUID.class),
                r.getObject("service_id", UUID.class),
                r.getString("service_name"),
                r.getString("method"),
                r.getString("unit"),
                r.getObject("host_id", UUID.class)
            ), roomServiceId);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.getFirst());
    }

    public boolean hasServiceUsage(UUID periodId, UUID roomServiceId) {
        Long count = jdbc.queryForObject("""
            select count(*) from service_usages where period_id = ? and room_service_id = ?
            """, Long.class, periodId, roomServiceId);
        return count != null && count > 0;
    }

    public boolean hasMatchingAdjustmentFee(UUID periodId, String description) {
        Long count = jdbc.queryForObject("""
            select count(*) from period_adjustments 
            where period_id = ? and type = 'FEE' and lower(trim(description)) = lower(trim(?))
            """, Long.class, periodId, description);
        return count != null && count > 0;
    }

    public void insertServiceUsage(UUID id, UUID periodId, UUID roomServiceId, BigDecimal quantity, Long manualAmount, UUID recordedBy, Instant recordedAt) {
        jdbc.update("""
            insert into service_usages(id, period_id, room_service_id, quantity, manual_amount, recorded_by, recorded_at, version)
            values (?, ?, ?, ?, ?, ?, ?, 0)
            """, id, periodId, roomServiceId, quantity, manualAmount, recordedBy, Timestamp.from(recordedAt));
    }

    public boolean hasActiveRentWaiver(UUID period) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
            select coalesce((select active from period_rent_waiver_events where period_id=? order by id desc limit 1),false)
            """, Boolean.class, period));
    }

    public void insertRentDiscount(UUID id, UUID period, String description, Long amount, UUID actor, Instant at) {
        jdbc.update("""
            insert into period_adjustments(id,period_id,type,description,amount,recorded_by,recorded_at,rent_discount)
            values (?,?,'DISCOUNT',?,?,?,?,true)
            """, id, period, description.trim(), amount, actor, Timestamp.from(at));
    }

    public void insertPeriodAdjustment(UUID id, UUID periodId, String type, String description, Long amount, UUID recordedBy, Instant recordedAt) {
        jdbc.update("""
            insert into period_adjustments(id, period_id, type, description, amount, recorded_by, recorded_at, version)
            values (?, ?, ?, ?, ?, ?, ?, 0)
            """, id, periodId, type, description.trim(), amount, recordedBy, Timestamp.from(recordedAt));
    }
}
