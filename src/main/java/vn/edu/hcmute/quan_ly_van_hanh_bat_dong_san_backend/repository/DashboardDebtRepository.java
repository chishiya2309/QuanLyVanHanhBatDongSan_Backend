package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class DashboardDebtRepository {

    private final EntityManager entities;
    private final ObjectMapper objectMapper;

    public record DebtSummaryRow(
            long unpaidInvoiceCount,
            BigDecimal totalCurrentDebt,
            long overdueInvoiceCount,
            BigDecimal totalOverdueDebt
    ) {}

    public DebtSummaryRow summarizeCurrentDebt(UUID hostId, UUID areaId, UUID buildingId, LocalDate today) {
        String sql = """
                SELECT i.due_date,
                       CAST(i.issued_snapshot AS VARCHAR),
                       COALESCE(pay.paid, 0)
                FROM invoices i
                JOIN billing_periods p ON p.id = i.period_id
                JOIN room_tenancies t ON t.id = p.tenancy_id
                JOIN contracts c ON c.id = t.rental_contract_id
                JOIN rooms r ON r.id = t.room_id
                JOIN floors f ON f.id = r.floor_id
                JOIN buildings b ON b.id = f.building_id
                JOIN areas a ON a.id = b.area_id AND a.host_id = c.host_id
                LEFT JOIN (
                    SELECT pm.invoice_id, COALESCE(SUM(pm.amount), 0) AS paid
                    FROM payments pm
                    WHERE pm.host_id = :hostId AND pm.status = 'CONFIRMED'
                    GROUP BY pm.invoice_id
                ) pay ON pay.invoice_id = i.id
                WHERE c.host_id = :hostId
                  AND i.lifecycle = 'ISSUED'
                  AND i.issued_snapshot IS NOT NULL
                  AND (CAST(:areaId AS uuid) IS NULL OR a.id = CAST(:areaId AS uuid))
                  AND (CAST(:buildingId AS uuid) IS NULL OR b.id = CAST(:buildingId AS uuid))
                """;

        List<?> rows = entities.createNativeQuery(sql)
                .setParameter("hostId", hostId)
                .setParameter("areaId", areaId)
                .setParameter("buildingId", buildingId)
                .getResultList();

        long unpaidCount = 0;
        BigDecimal totalCurrentDebt = BigDecimal.ZERO;
        long overdueCount = 0;
        BigDecimal totalOverdueDebt = BigDecimal.ZERO;

        for (Object item : rows) {
            var row = (Object[]) item;
            LocalDate dueDate = toLocalDate(row[0]);
            BigDecimal total = extractTotal(row[1]);
            BigDecimal paid = row[2] == null ? BigDecimal.ZERO : new BigDecimal(row[2].toString());
            BigDecimal remaining = total.subtract(paid);
            if (remaining.signum() > 0) {
                unpaidCount++;
                totalCurrentDebt = totalCurrentDebt.add(remaining);
                if (dueDate != null && dueDate.isBefore(today)) {
                    overdueCount++;
                    totalOverdueDebt = totalOverdueDebt.add(remaining);
                }
            }
        }

        return new DebtSummaryRow(unpaidCount, totalCurrentDebt, overdueCount, totalOverdueDebt);
    }

    private BigDecimal extractTotal(Object snapshotObj) {
        if (snapshotObj == null) {
            return BigDecimal.ZERO;
        }
        String raw = snapshotObj.toString();
        if (raw.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            JsonNode root = objectMapper.readTree(raw);
            JsonNode totalNode = root.get("total");
            if (totalNode == null || totalNode.isNull()) {
                return BigDecimal.ZERO;
            }
            return new BigDecimal(totalNode.asString());
        } catch (Exception ex) {
            return BigDecimal.ZERO;
        }
    }

    private static LocalDate toLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate d) {
            return d;
        }
        if (value instanceof Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        return LocalDate.parse(value.toString());
    }
}
