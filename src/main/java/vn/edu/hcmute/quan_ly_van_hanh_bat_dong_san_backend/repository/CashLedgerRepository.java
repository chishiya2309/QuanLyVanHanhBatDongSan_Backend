package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialLedgerFilter;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinanceFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerPage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class CashLedgerRepository {
    private final EntityManager entities;

    public static final String UNASSIGNED = "~";
    public static final Map<String, String> DIMENSIONS = Map.of(
            "area", "e.area_id", "building", "e.building_id", "room", "e.room_id",
            "source", "e.source_id", "category", "e.category_code", "composition", "e.composition");

    static final String FILTERED = """
            WITH filtered AS (
                SELECT e.*, p.method AS payment_method, g.name AS category_name,
                    CASE WHEN e.origin='INTERNAL_TRANSFER' THEN 'TRANSFER'
                         WHEN e.origin IN ('DEPOSIT_RECEIPT','DEPOSIT_REFUND') THEN 'DEPOSIT'
                         WHEN e.category_code IN ('BUSINESS_REVENUE','RENT','SERVICE') THEN 'RENTAL_IN'
                         WHEN e.category_code IN ('OPERATING_EXPENSE','MAINTENANCE','REPAIR') THEN 'OPERATING_OUT'
                         WHEN e.category_code IS NULL THEN 'UNCLASSIFIED'
                         ELSE 'OTHER' END AS composition,
                    CASE WHEN e.correction_kind='REVERSAL' THEN -e.amount ELSE e.amount END AS contribution,
                    CASE WHEN e.correction_kind='REVERSAL'
                         THEN CASE WHEN e.direction='IN' THEN 'OUT' ELSE 'IN' END
                         ELSE e.direction END AS report_direction
                FROM cash_entries e
                LEFT JOIN payments p ON p.id=coalesce(e.payment_id,e.adjusted_payment_id) AND p.host_id=e.host_id
                LEFT JOIN cash_categories g ON g.code=e.category_code
                WHERE e.host_id=:host AND e.occurred_at>=:start AND e.occurred_at<:end
                  AND e.amount>0
                  AND (p.status='CONFIRMED'
                       OR (e.origin<>'INVOICE_PAYMENT' AND e.payment_id IS NULL AND e.adjusted_payment_id IS NULL))
            )
            """;

    static final String CLASSIFICATION = """
            , classified AS (
                SELECT e.*,
                    CASE
                        WHEN e.origin IN ('INTERNAL_TRANSFER','DEPOSIT_RECEIPT','DEPOSIT_REFUND') THEN 'EXCLUDED'
                        WHEN e.origin = 'INVOICE_PAYMENT' AND e.report_direction = 'IN' THEN 'REVENUE'
                        WHEN e.confirmed_at IS NULL THEN 'UNKNOWN'
                        WHEN e.origin = 'MANUAL' AND e.report_direction = 'IN'
                            AND e.category_code IN ('BUSINESS_REVENUE','RENT','SERVICE') THEN 'REVENUE'
                        WHEN e.origin = 'MANUAL' AND e.report_direction = 'OUT'
                            AND e.category_code IN ('OPERATING_EXPENSE','MAINTENANCE','REPAIR') THEN 'EXPENSE'
                        ELSE 'UNKNOWN'
                    END AS kind
                FROM filtered e
            )
            """;

    public record Scope(UUID areaId, UUID buildingId, UUID roomId) {}
    public record Aggregate(String dimension, String key, String label, BigDecimal in, BigDecimal out,
                            BigDecimal transferIn, BigDecimal transferOut) {}

    public Scope scope(UUID host, UUID area, UUID building, UUID room) {
        Scope actual = new Scope(area, building, room);
        if (room != null) {
            var row = first("""
                    SELECT a.id,b.id,r.id FROM rooms r JOIN floors f ON f.id=r.floor_id
                    JOIN buildings b ON b.id=f.building_id JOIN areas a ON a.id=b.area_id
                    WHERE a.host_id=:host AND r.id=:id
                    """, host, room);
            actual = new Scope(toUuid(row[0]), toUuid(row[1]), room);
        } else if (building != null) {
            var row = first("""
                    SELECT a.id,b.id FROM buildings b JOIN areas a ON a.id=b.area_id
                    WHERE a.host_id=:host AND b.id=:id
                    """, host, building);
            actual = new Scope(toUuid(row[0]), building, null);
        } else if (area != null) {
            if (entities.createNativeQuery("SELECT id FROM areas WHERE host_id=:host AND id=:id")
                    .setParameter("host", host).setParameter("id", area).getResultList().isEmpty()) {
                throw missing();
            }
        }
        if ((area != null && !area.equals(actual.areaId()))
                || (building != null && !building.equals(actual.buildingId()))) {
            throw new BadRequestException("Bộ lọc bất động sản không nhất quán.");
        }
        return actual;
    }

    private static UUID toUuid(Object value) {
        if (value == null) return null;
        if (value instanceof UUID u) return u;
        if (value instanceof byte[] bytes && bytes.length == 16) {
            var bb = java.nio.ByteBuffer.wrap(bytes);
            return new UUID(bb.getLong(), bb.getLong());
        }
        return UUID.fromString(value.toString());
    }

    public record ReportLabels(String businessName, String area, String building, String room, String source) {}

    public ReportLabels reportLabels(UUID host, Scope scope, UUID source) {
        var rows = entities.createNativeQuery("""
                SELECT h.business_name,a.name,b.name,r.code,fs.name
                FROM hosts h
                LEFT JOIN areas a ON a.id=cast(:area AS uuid) AND a.host_id=h.id
                LEFT JOIN buildings b ON b.id=cast(:building AS uuid) AND b.area_id=a.id
                LEFT JOIN rooms r ON r.id=cast(:room AS uuid)
                    AND EXISTS (SELECT 1 FROM floors f WHERE f.id=r.floor_id AND f.building_id=b.id)
                LEFT JOIN funding_sources fs ON fs.id=cast(:source AS uuid) AND fs.host_id=h.id
                WHERE h.id=:host
                """).setParameter("host", host).setParameter("area", scope.areaId())
                .setParameter("building", scope.buildingId()).setParameter("room", scope.roomId())
                .setParameter("source", source).getResultList();
        if (rows.isEmpty()) throw new ResourceNotFoundException("Không tìm thấy thông tin Host.");
        var r = (Object[]) rows.getFirst();
        return new ReportLabels((String) r[0], (String) r[1], (String) r[2], (String) r[3], (String) r[4]);
    }

    private Object[] first(String sql, UUID host, UUID id) {
        var rows = entities.createNativeQuery(sql).setParameter("host", host).setParameter("id", id)
                .getResultList();
        if (rows.isEmpty()) throw missing();
        return (Object[]) rows.getFirst();
    }

    public void validateCategories(List<String> categories) {
        var codes = categories.stream().distinct().filter(code -> !UNASSIGNED.equals(code)).toList();
        if (!codes.isEmpty() && ((Number) entities.createNativeQuery(
                "SELECT count(*) FROM cash_categories WHERE code IN (:codes)")
                .setParameter("codes", codes).getSingleResult()).intValue() != codes.size()) {
            throw new BadRequestException("Danh mục giao dịch không hợp lệ.");
        }
    }

    public List<Aggregate> aggregate(UUID host, FinanceFilter filter, Instant start, Instant end, boolean daily) {
        String sql = """
                SELECT g.dimension, g.key, max(g.label),
                    coalesce(sum(e.contribution) FILTER (WHERE e.transfer_id IS NULL AND e.report_direction='IN'),0),
                    coalesce(sum(e.contribution) FILTER (WHERE e.transfer_id IS NULL AND e.report_direction='OUT'),0),
                    coalesce(sum(e.contribution) FILTER (WHERE e.transfer_id IS NOT NULL AND e.report_direction='IN'),0),
                    coalesce(sum(e.contribution) FILTER (WHERE e.transfer_id IS NOT NULL AND e.report_direction='OUT'),0)
                FROM filtered e
                LEFT JOIN funding_sources s ON s.id=e.source_id AND s.host_id=e.host_id
                LEFT JOIN areas a ON a.id=e.area_id AND a.host_id=e.host_id
                LEFT JOIN buildings b ON b.id=e.building_id AND b.area_id=a.id
                LEFT JOIN floors f ON f.building_id=b.id AND f.id=(SELECT floor_id FROM rooms WHERE id=e.room_id)
                LEFT JOIN rooms r ON r.id=e.room_id AND r.floor_id=f.id
                CROSS JOIN LATERAL (VALUES
                    ('total', '', ''),
                    ('month', cast(cast(date_trunc('month', e.occurred_at AT TIME ZONE 'Asia/Ho_Chi_Minh') AS date) AS text), ''),
                    ('area', coalesce(cast(e.area_id AS text),'~'), a.name),
                    ('building', coalesce(cast(e.building_id AS text),'~'), b.name),
                    ('room', coalesce(cast(e.room_id AS text),'~'), r.code),
                    ('source', cast(e.source_id AS text), s.name),
                    ('category', coalesce(e.category_code,'~'), e.category_name),
                    ('composition', e.composition, e.composition)
                    %s
                ) g(dimension,key,label)
                """.formatted(daily
                ? ", ('day', cast(cast(e.occurred_at AT TIME ZONE 'Asia/Ho_Chi_Minh' AS date) AS text), '')" : "");
        List<?> rows = filteredQuery(sql, " GROUP BY g.dimension,g.key ORDER BY g.dimension,g.key",
                host, filter, start, end).getResultList();
        return rows.stream().map(result -> {
            var row = (Object[]) result;
            return new Aggregate((String) row[0], (String) row[1], (String) row[2],
                    decimal(row[3]), decimal(row[4]), decimal(row[5]), decimal(row[6]));
        }).toList();
    }

    public CashLedgerPage entries(UUID host, FinanceFilter filter, Instant start, Instant end,
                                  int page, int size, UUID entryId) {
        return entries(host, filter, start, end, page, size, entryId, null);
    }

    public CashLedgerPage entries(UUID host, FinanceFilter filter, Instant start, Instant end,
                                  int page, int size, UUID entryId, FinancialLedgerFilter financial) {
        var source = financial == null ? "filtered" : "classified";
        var idPredicate = entryId == null ? "" : " AND e.id=:entryId";
        var count = filteredQuery("SELECT count(*)"
                + (financial == null ? "" : ", coalesce(sum(e.contribution),0)")
                + " FROM " + source + " e", idPredicate, host, filter, start, end, financial);
        if (entryId != null) count.setParameter("entryId", entryId);
        var totals = count.getSingleResult();
        var total = financial == null ? (Number) totals : (Number) ((Object[]) totals)[0];
        var contribution = financial == null ? null : decimal(((Object[]) totals)[1]);
        if (size == 0) return new CashLedgerPage(List.of(), page, 0, total.longValue(), contribution);
        var items = filteredQuery("""
                SELECT e.id,e.source_id,e.amount,e.direction,e.origin,e.category_code,e.occurred_at,e.recorded_at,
                    e.confirmed_at,e.confirmed_by,coalesce(e.method,e.payment_method),e.area_id,e.building_id,e.room_id,e.transfer_id,
                    e.adjusts_id,e.correction_kind,e.deposit_id,e.settlement_id,coalesce(e.payment_id,e.adjusted_payment_id),e.note,
                    (SELECT string_agg(cast(c.id AS text),',' ORDER BY c.recorded_at,c.id)
                     FROM cash_entries c WHERE c.host_id=e.host_id AND c.adjusts_id=e.id),
                    e.report_direction,e.contribution,
                    CASE WHEN e.confirmed_by IS NOT NULL THEN 'HOST_CONFIRMED'
                         WHEN e.payment_id IS NOT NULL THEN 'PAYMENT_CONFIRMED'
                         ELSE 'LEGACY_LEDGER' END
                FROM %s e
                """.formatted(source), idPredicate + " ORDER BY e.occurred_at DESC,e.id DESC",
                host, filter, start, end, financial);
        if (entryId != null) items.setParameter("entryId", entryId);
        List<?> rows = items.setFirstResult(page * size).setMaxResults(size).getResultList();
        return new CashLedgerPage(rows.stream().map(result -> {
            var r = (Object[]) result;
            return new CashLedgerPage.Entry((UUID) r[0], (UUID) r[1], ((Number) r[2]).longValue(),
                    (String) r[3], (String) r[4], (String) r[5], instant(r[6]), instant(r[7]), instant(r[8]),
                    (UUID) r[9], (String) r[10], (UUID) r[11], (UUID) r[12], (UUID) r[13], (UUID) r[14],
                    (UUID) r[15], (String) r[16], (UUID) r[17], (UUID) r[18], (UUID) r[19], (String) r[20],
                    r[21] == null ? List.of() : Arrays.stream(((String) r[21]).split(",")).map(UUID::fromString).toList(),
                    (String) r[22], ((Number) r[23]).longValue(), (String) r[24]);
        }).toList(), page, size, total.longValue(), contribution);
    }

    private Query filteredQuery(String select, String tail, UUID host, FinanceFilter filter, Instant start, Instant end) {
        return filteredQuery(select, tail, host, filter, start, end, null);
    }

    private Query filteredQuery(String select, String tail, UUID host, FinanceFilter filter, Instant start, Instant end,
                                FinancialLedgerFilter financial) {
        var params = new LinkedHashMap<String, Object>();
        params.put("host", host);
        params.put("start", start);
        params.put("end", end);
        var where = new StringBuilder(" WHERE true");
        equality(where, params, "e.area_id", "area", filter.areaId());
        equality(where, params, "e.building_id", "building", filter.buildingId());
        equality(where, params, "e.room_id", "room", filter.roomId());
        equality(where, params, "e.source_id", "source", filter.sourceId());
        if (!filter.transactionCategory().isEmpty()) {
            where.append(" AND coalesce(e.category_code,'~') IN (:categories)");
            params.put("categories", filter.transactionCategory());
        }
        if (filter.dimension() != null) {
            equality(where, params, "coalesce(cast(" + DIMENSIONS.get(filter.dimension()) + " AS text),'~')",
                    "groupKey", filter.groupKey());
        }
        if (financial != null) {
            equality(where, params, "e.kind", "financialKind", financial.financialImpact().factKind());
            equality(where, params, "e.category_code", "financialCategory", financial.financialCategoryCode());
            if (financial.uncategorized()) where.append(" AND e.category_name IS NULL");
        }
        String classification = financial == null ? "" : CLASSIFICATION;
        Query query = entities.createNativeQuery(FILTERED + classification + select + where + tail);
        params.forEach(query::setParameter);
        return query;
    }

    private static void equality(StringBuilder where, Map<String, Object> params, String column, String name, Object value) {
        if (value != null) {
            where.append(" AND ").append(column).append("=:").append(name);
            params.put(name, value);
        }
    }

    private static BigDecimal decimal(Object result) { return new BigDecimal(result.toString()); }

    static Instant instant(Object result) {
        return switch (result) {
            case null -> null;
            case Instant value -> value;
            case OffsetDateTime value -> value.toInstant();
            case java.sql.Timestamp value -> value.toInstant();
            default -> throw new IllegalStateException("Unexpected timestamp: " + result.getClass());
        };
    }

    private static ResourceNotFoundException missing() {
        return new ResourceNotFoundException("Bất động sản không tồn tại trong phạm vi quản lý.");
    }
}

