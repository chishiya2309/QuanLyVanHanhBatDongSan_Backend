package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfitLossFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfitLossFilter.Metric;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProfitLossReport.Entry;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ProfitLossRepository {
    private final EntityManager entities;

    private static final String FACTS = CashLedgerRepository.FILTERED + CashLedgerRepository.CLASSIFICATION + """
            , facts AS (
                SELECT c.*,
                    CASE WHEN kind='REVENUE' THEN contribution ELSE 0 END AS revenue,
                    CASE WHEN kind='EXPENSE' THEN contribution ELSE 0 END AS expense
                FROM classified c
                WHERE kind<>'EXCLUDED'
                  AND (cast(:area AS uuid) IS NULL OR c.area_id=:area)
                  AND (cast(:building AS uuid) IS NULL OR c.building_id=:building)
                  AND (cast(:room AS uuid) IS NULL OR c.room_id=:room)
            )
            """;

    private static final String SUMS = """
            coalesce(sum(e.revenue),0), coalesce(sum(e.expense),0),
            coalesce(sum(e.expense) FILTER (WHERE e.room_id IS NOT NULL),0),
            count(*) FILTER (WHERE e.kind<>'UNKNOWN'),
            count(*) FILTER (WHERE e.kind='UNKNOWN'),
            coalesce(sum(e.contribution) FILTER (WHERE e.kind='UNKNOWN' AND e.report_direction='IN'),0),
            coalesce(sum(e.contribution) FILTER (WHERE e.kind='UNKNOWN' AND e.report_direction='OUT'),0)
            """;

    public record Summary(BigDecimal revenue, BigDecimal expense, BigDecimal directExpense,
                          long recognized, long unknown, BigDecimal unknownIn, BigDecimal unknownOut) {}
    public record Group(String dimension, String key, String label, UUID buildingId, Summary summary) {}
    public record Details(Summary summary, long totalElements, List<Entry> entries) {}

    public record ExpenseGroup(String code, String label, BigDecimal expense, long count,
                               long unknownCount, BigDecimal unknownIn, BigDecimal unknownOut,
                               BigDecimal hostLevelExpense, long hostLevelCount) {}

    public List<ExpenseGroup> expenseGroups(UUID host, ProfitLossFilter filter, Instant start, Instant end) {
        List<?> rows = query("""
                SELECT e.kind, CASE WHEN e.kind='EXPENSE' AND e.category_name IS NOT NULL THEN e.category_code END,
                    max(e.category_name), coalesce(sum(e.expense),0), count(*),
                    coalesce(sum(e.contribution) FILTER (WHERE e.kind='UNKNOWN' AND e.report_direction='IN'),0),
                    coalesce(sum(e.contribution) FILTER (WHERE e.kind='UNKNOWN' AND e.report_direction='OUT'),0),
                    coalesce(sum(e.expense) FILTER (WHERE e.area_id IS NULL AND e.building_id IS NULL AND e.room_id IS NULL),0),
                    count(*) FILTER (WHERE e.kind='EXPENSE' AND e.area_id IS NULL AND e.building_id IS NULL AND e.room_id IS NULL)
                FROM facts e
                WHERE e.kind IN ('EXPENSE','UNKNOWN')
                GROUP BY 1,2
                """, host, filter, start, end).getResultList();
        return rows.stream().map(value -> {
            var row = (Object[]) value;
            boolean expense = "EXPENSE".equals(row[0]);
            long count = ((Number) row[4]).longValue();
            return new ExpenseGroup((String) row[1], (String) row[2], decimal(row[3]), expense ? count : 0,
                    expense ? 0 : count, decimal(row[5]), decimal(row[6]), decimal(row[7]),
                    ((Number) row[8]).longValue());
        }).toList();
    }

    public List<Group> groups(UUID host, ProfitLossFilter filter, Instant start, Instant end, boolean daily) {
        String bucket = daily ? "day" : "month";
        String sql = """
                SELECT g.dimension,g.key,max(g.label),g.building_id,
                """ + SUMS + """
                FROM facts e
                LEFT JOIN buildings b ON b.id=e.building_id AND EXISTS (
                    SELECT 1 FROM areas a WHERE a.id=b.area_id AND a.host_id=e.host_id
                )
                LEFT JOIN rooms r ON r.id=e.room_id AND EXISTS (
                    SELECT 1 FROM floors f JOIN buildings rb ON rb.id=f.building_id
                    JOIN areas a ON a.id=rb.area_id WHERE f.id=r.floor_id AND a.host_id=e.host_id
                )
                CROSS JOIN LATERAL (VALUES
                    ('total', '', '', cast(null AS uuid), true),
                    ('period', cast(cast(date_trunc('%s', e.occurred_at AT TIME ZONE 'Asia/Ho_Chi_Minh') AS date) AS text),
                        '', null, e.kind<>'UNKNOWN'),
                    ('building', cast(e.building_id AS text), b.name, null, e.building_id IS NOT NULL AND e.kind<>'UNKNOWN'),
                    ('room', cast(e.room_id AS text), r.code, e.building_id, e.room_id IS NOT NULL AND e.kind<>'UNKNOWN'),
                    ('expense', coalesce(e.category_code,'~'), e.category_name, null, e.kind='EXPENSE'),
                    ('unallocated', '', '', null, e.building_id IS NULL AND e.kind<>'UNKNOWN')
                ) g(dimension,key,label,building_id,included)
                WHERE g.included
                GROUP BY g.dimension,g.key,g.building_id
                ORDER BY g.dimension,g.key,g.building_id
                """.formatted(bucket);
        List<?> rows = query(sql, host, filter, start, end).getResultList();
        return rows.stream().map(result -> {
            var row = (Object[]) result;
            return new Group((String) row[0], (String) row[1], (String) row[2], (UUID) row[3], summary(row, 4));
        }).toList();
    }

    public Details details(UUID host, ProfitLossFilter filter, Instant start, Instant end,
                           Metric metric, String category, boolean unallocated, int page, int size) {
        String predicate = switch (metric) {
            case REVENUE -> "e.kind='REVENUE'";
            case EXPENSE -> "e.kind='EXPENSE'";
            case PROFIT, PROFIT_MARGIN -> "e.kind IN ('REVENUE','EXPENSE')";
            case UNKNOWN -> "e.kind='UNKNOWN'";
        };
        String where = " FROM facts e WHERE " + predicate
                + (category != null ? " AND coalesce(e.category_code,'~')=:category" : "")
                + (unallocated ? " AND e.building_id IS NULL" : "");
        var total = query("SELECT " + SUMS + ", count(*)" + where, host, filter, start, end);
        var items = query("""
                SELECT e.id,e.occurred_at,e.kind,e.origin,e.category_code,e.amount,e.revenue,e.expense,
                    e.area_id,e.building_id,e.room_id,coalesce(e.payment_id,e.adjusted_payment_id),
                    e.adjusts_id,e.correction_kind,e.settlement_id,e.contribution,e.report_direction
                """ + where + " ORDER BY e.occurred_at DESC,e.id DESC", host, filter, start, end);
        if (category != null) {
            total.setParameter("category", category);
            items.setParameter("category", category);
        }
        var sums = (Object[]) total.getSingleResult();
        List<?> rows = items.setFirstResult(page * size).setMaxResults(size).getResultList();
        return new Details(summary(sums, 0), ((Number) sums[7]).longValue(),
                rows.stream().map(row -> entry((Object[]) row, metric)).toList());
    }

    private Query query(String sql, UUID host, ProfitLossFilter filter, Instant start, Instant end) {
        return entities.createNativeQuery(FACTS + sql)
                .setParameter("host", host).setParameter("start", start).setParameter("end", end)
                .setParameter("area", filter.areaId()).setParameter("building", filter.buildingId())
                .setParameter("room", filter.roomId());
    }

    private static Summary summary(Object[] row, int offset) {
        return new Summary(decimal(row[offset]), decimal(row[offset + 1]), decimal(row[offset + 2]),
                ((Number) row[offset + 3]).longValue(), ((Number) row[offset + 4]).longValue(),
                decimal(row[offset + 5]), decimal(row[offset + 6]));
    }

    private static Entry entry(Object[] row, Metric metric) {
        var amount = decimal(row[5]);
        var revenue = decimal(row[6]);
        var expense = decimal(row[7]);
        var contribution = switch (metric) {
            case REVENUE -> revenue;
            case EXPENSE -> expense;
            case PROFIT, PROFIT_MARGIN -> revenue.subtract(expense);
            case UNKNOWN -> decimal(row[15]);
        };
        return new Entry((UUID) row[0], CashLedgerRepository.instant(row[1]), (String) row[2],
                (String) row[3], (String) row[4], amount, contribution, revenue, expense,
                (UUID) row[8], (UUID) row[9], (UUID) row[10], (UUID) row[11],
                (UUID) row[12], (String) row[13], (UUID) row[14], (String) row[16]);
    }

    private static BigDecimal decimal(Object value) {
        return new BigDecimal(value.toString());
    }
}
