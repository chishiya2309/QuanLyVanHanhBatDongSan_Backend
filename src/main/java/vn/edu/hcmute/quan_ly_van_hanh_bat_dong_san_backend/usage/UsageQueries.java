package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

@Component
@RequiredArgsConstructor
public class UsageQueries {
    private final JdbcTemplate jdbc;
    private final UsageAccess access;

    public UsageDtos.UsageContext getContext(UUID periodId) {
        var actor = access.require();

        var periodData = jdbc.query("""
            select p.id as period_id, p.status as period_status, p.from_date, p.to_date,
                   p.cycle_start, p.cycle_end, p.version as period_version,
                   r.id as room_id, r.code as room_code,
                   b.id as building_id, b.name as building_name,
                   c.host_id,
                   (select lifecycle from invoices where period_id = p.id) as invoice_status
            from billing_periods p
            join room_tenancies t on t.id = p.tenancy_id
            join contracts c on c.id = t.rental_contract_id
            join rooms r on r.id = t.room_id
            join floors f on f.id = r.floor_id
            join buildings b on b.id = f.building_id
            where p.id = ? and c.host_id = ?
            """, (r, n) -> new PeriodContextRaw(
                r.getObject("period_id", UUID.class),
                r.getString("period_status"),
                r.getDate("from_date").toLocalDate(),
                r.getDate("to_date").toLocalDate(),
                r.getDate("cycle_start").toLocalDate(),
                r.getDate("cycle_end").toLocalDate(),
                r.getLong("period_version"),
                r.getObject("room_id", UUID.class),
                r.getString("room_code"),
                r.getObject("building_id", UUID.class),
                r.getString("building_name"),
                r.getObject("host_id", UUID.class),
                r.getString("invoice_status")
            ), periodId, actor.hostId());

        if (periodData.isEmpty()) {
            throw UsageFailure.missing("Không tìm thấy kỳ tính phí trong phạm vi quản lý");
        }
        var p = periodData.getFirst();

        // 1. Existing service usages
        var usages = jdbc.query("""
            select u.id, u.period_id, u.room_service_id, cs.name as service_name, cs.method,
                   u.quantity, u.manual_amount, u.recorded_at
            from service_usages u
            join room_service_configs rsc on rsc.id = u.room_service_id
            join catalog_services cs on cs.id = rsc.service_id
            where u.period_id = ?
            order by u.recorded_at asc
            """, (r, n) -> new UsageDtos.ServiceUsageItem(
                r.getObject("id", UUID.class),
                r.getObject("period_id", UUID.class),
                r.getObject("room_service_id", UUID.class),
                r.getString("service_name"),
                r.getString("method"),
                r.getBigDecimal("quantity"),
                r.getObject("manual_amount", Long.class),
                r.getTimestamp("recorded_at").toInstant()
            ), periodId);

        // Map for quick check
        Map<UUID, UsageDtos.ServiceUsageItem> usageByConfig = new HashMap<>();
        for (var u : usages) {
            usageByConfig.put(u.roomServiceId(), u);
        }

        // 2. Applicable QUANTITY services
        var quantityConfigs = jdbc.query("""
            select rsc.id as room_service_id, cs.name as service_name, cs.unit,
                   rsc.default_quantity
            from room_service_configs rsc
            join catalog_services cs on cs.id = rsc.service_id
            where rsc.room_id = ? and cs.method = 'QUANTITY' and cs.host_id = ?
            order by cs.name asc
            """, (r, n) -> new RawQuantityConfig(
                r.getObject("room_service_id", UUID.class),
                r.getString("service_name"),
                r.getString("unit"),
                r.getBigDecimal("default_quantity")
            ), p.roomId, actor.hostId());

        List<UsageDtos.QuantityServiceItem> quantityItems = new ArrayList<>();
        for (var q : quantityConfigs) {
            var existing = usageByConfig.get(q.roomServiceId);
            quantityItems.add(new UsageDtos.QuantityServiceItem(
                q.roomServiceId,
                q.serviceName,
                q.unit,
                q.defaultQuantity,
                existing != null,
                existing != null ? existing.quantity() : null
            ));
        }

        // 3. Applicable CUSTOM services
        var customConfigs = jdbc.query("""
            select rsc.id as room_service_id, cs.name as service_name, cs.unit
            from room_service_configs rsc
            join catalog_services cs on cs.id = rsc.service_id
            where rsc.room_id = ? and cs.method = 'CUSTOM' and cs.host_id = ?
            order by cs.name asc
            """, (r, n) -> new RawCustomConfig(
                r.getObject("room_service_id", UUID.class),
                r.getString("service_name"),
                r.getString("unit")
            ), p.roomId, actor.hostId());

        List<UsageDtos.CustomServiceItem> customItems = new ArrayList<>();
        for (var c : customConfigs) {
            var existing = usageByConfig.get(c.roomServiceId);
            customItems.add(new UsageDtos.CustomServiceItem(
                c.roomServiceId,
                c.serviceName,
                c.unit,
                existing != null,
                existing != null ? existing.manualAmount() : null
            ));
        }

        // 4. Existing adjustments
        var adjustments = jdbc.query("""
            select id, period_id, type, description, amount, recorded_at
            from period_adjustments
            where period_id = ?
            order by recorded_at asc
            """, (r, n) -> new UsageDtos.AdjustmentItem(
                r.getObject("id", UUID.class),
                r.getObject("period_id", UUID.class),
                r.getString("type"),
                r.getString("description"),
                r.getLong("amount"),
                r.getTimestamp("recorded_at").toInstant()
            ), periodId);

        boolean isPeriodOpen = "OPEN".equalsIgnoreCase(p.periodStatus);
        boolean isInvoiceNotIssued = p.invoiceStatus == null || !"ISSUED".equalsIgnoreCase(p.invoiceStatus);
        boolean canRecord = isPeriodOpen && isInvoiceNotIssued;

        String versionToken = computeVersion(p.periodId, p.periodVersion, p.periodStatus, p.invoiceStatus, usages.size(), adjustments.size());

        return new UsageDtos.UsageContext(
            p.periodId,
            p.roomId,
            p.roomCode,
            p.buildingId,
            p.buildingName,
            p.fromDate,
            p.toDate,
            p.cycleStart,
            p.cycleEnd,
            p.periodStatus,
            p.invoiceStatus != null ? p.invoiceStatus : "NONE",
            canRecord,
            versionToken,
            quantityItems,
            customItems,
            usages,
            adjustments
        );
    }

    public String computeVersion(UUID periodId, long periodVersion, String periodStatus, String invoiceStatus, int usageCount, int adjCount) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            String raw = String.format("%s|%d|%s|%s|%d|%d",
                periodId, periodVersion,
                periodStatus != null ? periodStatus : "",
                invoiceStatus != null ? invoiceStatus : "",
                usageCount, adjCount);
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException("Lỗi sinh version token", e);
        }
    }

    private record PeriodContextRaw(
        UUID periodId, String periodStatus, java.time.LocalDate fromDate, java.time.LocalDate toDate,
        java.time.LocalDate cycleStart, java.time.LocalDate cycleEnd, long periodVersion,
        UUID roomId, String roomCode, UUID buildingId, String buildingName, UUID hostId, String invoiceStatus
    ) {}

    private record RawQuantityConfig(UUID roomServiceId, String serviceName, String unit, BigDecimal defaultQuantity) {}
    private record RawCustomConfig(UUID roomServiceId, String serviceName, String unit) {}
}
