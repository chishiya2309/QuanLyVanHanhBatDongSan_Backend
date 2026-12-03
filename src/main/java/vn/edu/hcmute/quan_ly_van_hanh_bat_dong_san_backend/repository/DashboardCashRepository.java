package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class DashboardCashRepository {

    private final EntityManager entities;

    private static final String VALID_ENTRIES_CTE = """
            WITH valid_entries AS (
                SELECT e.area_id,
                       e.building_id,
                       e.origin,
                       e.affects_profit,
                       e.occurred_at,
                       CASE WHEN e.correction_kind = 'REVERSAL' THEN -e.amount ELSE e.amount END AS contribution,
                       CASE WHEN e.correction_kind = 'REVERSAL'
                            THEN CASE WHEN e.direction = 'IN' THEN 'OUT' ELSE 'IN' END
                            ELSE e.direction END AS report_direction
                FROM cash_entries e
                LEFT JOIN payments p
                       ON p.id = COALESCE(e.payment_id, e.adjusted_payment_id)
                      AND p.host_id = e.host_id
                WHERE e.host_id = :hostId
                  AND e.occurred_at >= :start
                  AND e.occurred_at < :endExclusive
                  AND e.amount > 0
                  AND (p.status = 'CONFIRMED'
                       OR (e.origin <> 'INVOICE_PAYMENT'
                           AND e.payment_id IS NULL
                           AND e.adjusted_payment_id IS NULL))
            )
            """;

    public record FinanceSummaryRow(
            long entryCount,
            BigDecimal actualIncome,
            BigDecimal actualExpense,
            BigDecimal profitIncome,
            BigDecimal profitExpense,
            BigDecimal nonProfitIncome,
            BigDecimal nonProfitExpense,
            BigDecimal depositIn,
            BigDecimal depositOut,
            BigDecimal internalTransferIn,
            BigDecimal internalTransferOut,
            BigDecimal otherNonProfitIn,
            BigDecimal otherNonProfitOut
    ) {}

    public record FinanceBucketRow(
            LocalDate bucketDate,
            BigDecimal actualIncome,
            BigDecimal actualExpense,
            BigDecimal profitIncome,
            BigDecimal profitExpense
    ) {}

    public FinanceSummaryRow summarizeFinance(UUID hostId, UUID areaId, UUID buildingId,
                                              Instant start, Instant endExclusive) {
        String sql = VALID_ENTRIES_CTE + """
                SELECT
                    COUNT(*),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'IN'), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'OUT'), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'IN' AND affects_profit = TRUE), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'OUT' AND affects_profit = TRUE), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'IN' AND affects_profit = FALSE), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'OUT' AND affects_profit = FALSE), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'IN' AND affects_profit = FALSE
                                                       AND origin IN ('DEPOSIT_RECEIPT', 'DEPOSIT_REFUND')), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'OUT' AND affects_profit = FALSE
                                                       AND origin IN ('DEPOSIT_RECEIPT', 'DEPOSIT_REFUND')), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'IN' AND affects_profit = FALSE
                                                       AND origin = 'INTERNAL_TRANSFER'), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'OUT' AND affects_profit = FALSE
                                                       AND origin = 'INTERNAL_TRANSFER'), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'IN' AND affects_profit = FALSE
                                                       AND origin NOT IN ('DEPOSIT_RECEIPT', 'DEPOSIT_REFUND', 'INTERNAL_TRANSFER')), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'OUT' AND affects_profit = FALSE
                                                       AND origin NOT IN ('DEPOSIT_RECEIPT', 'DEPOSIT_REFUND', 'INTERNAL_TRANSFER')), 0)
                FROM valid_entries
                WHERE (CAST(:areaId AS uuid) IS NULL OR area_id = CAST(:areaId AS uuid))
                  AND (CAST(:buildingId AS uuid) IS NULL OR building_id = CAST(:buildingId AS uuid))
                """;
        var row = (Object[]) entities.createNativeQuery(sql)
                .setParameter("hostId", hostId)
                .setParameter("start", start)
                .setParameter("endExclusive", endExclusive)
                .setParameter("areaId", areaId)
                .setParameter("buildingId", buildingId)
                .getSingleResult();
        return new FinanceSummaryRow(
                ((Number) row[0]).longValue(),
                decimal(row[1]),
                decimal(row[2]),
                decimal(row[3]),
                decimal(row[4]),
                decimal(row[5]),
                decimal(row[6]),
                decimal(row[7]),
                decimal(row[8]),
                decimal(row[9]),
                decimal(row[10]),
                decimal(row[11]),
                decimal(row[12])
        );
    }

    public boolean hasUnallocatedParentEntries(UUID hostId, UUID areaId, Instant start, Instant endExclusive) {
        String sql = VALID_ENTRIES_CTE + """
                SELECT EXISTS (
                    SELECT 1
                    FROM valid_entries
                    WHERE building_id IS NULL
                      AND (area_id IS NULL OR area_id = CAST(:areaId AS uuid))
                )
                """;
        Object result = entities.createNativeQuery(sql)
                .setParameter("hostId", hostId)
                .setParameter("start", start)
                .setParameter("endExclusive", endExclusive)
                .setParameter("areaId", areaId)
                .getSingleResult();
        return Boolean.TRUE.equals(result);
    }

    public List<FinanceBucketRow> aggregateFinanceSeries(UUID hostId, UUID areaId, UUID buildingId,
                                                         Instant start, Instant endExclusive, boolean daily) {
        String unit = daily ? "day" : "month";
        String sql = VALID_ENTRIES_CTE + """
                SELECT
                    CAST(date_trunc('%s', occurred_at AT TIME ZONE 'Asia/Ho_Chi_Minh') AS date) AS bucket_date,
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'IN'), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'OUT'), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'IN' AND affects_profit = TRUE), 0),
                    COALESCE(SUM(contribution) FILTER (WHERE report_direction = 'OUT' AND affects_profit = TRUE), 0)
                FROM valid_entries
                WHERE (CAST(:areaId AS uuid) IS NULL OR area_id = CAST(:areaId AS uuid))
                  AND (CAST(:buildingId AS uuid) IS NULL OR building_id = CAST(:buildingId AS uuid))
                GROUP BY 1
                ORDER BY 1 ASC
                """.formatted(unit);
        List<?> rows = entities.createNativeQuery(sql)
                .setParameter("hostId", hostId)
                .setParameter("start", start)
                .setParameter("endExclusive", endExclusive)
                .setParameter("areaId", areaId)
                .setParameter("buildingId", buildingId)
                .getResultList();
        return rows.stream().map(item -> {
            var row = (Object[]) item;
            return new FinanceBucketRow(
                    toLocalDate(row[0]),
                    decimal(row[1]),
                    decimal(row[2]),
                    decimal(row[3]),
                    decimal(row[4])
            );
        }).toList();
    }

    private static BigDecimal decimal(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate d) {
            return d;
        }
        if (value instanceof java.sql.Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        return LocalDate.parse(value.toString());
    }
}
