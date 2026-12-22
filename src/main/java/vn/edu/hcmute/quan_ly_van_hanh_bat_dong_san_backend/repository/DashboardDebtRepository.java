package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.UnpaidInvoiceSummaryResponse;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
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

    public record ContractDebtSummary(
            BigDecimal totalDebt,
            List<UnpaidInvoiceSummaryResponse> unpaidInvoices
    ) {
        public static ContractDebtSummary empty() {
            return new ContractDebtSummary(BigDecimal.ZERO, List.of());
        }
    }

    public ContractDebtSummary summarizeContractDebt(UUID hostId, UUID rentalContractId) {
        if (hostId == null || rentalContractId == null) {
            return ContractDebtSummary.empty();
        }
        String sql = """
                SELECT i.id,
                       i.number,
                       p.from_date,
                       p.to_date,
                       i.due_date,
                       CAST(i.issued_snapshot AS VARCHAR),
                       COALESCE(pay.paid, 0)
                FROM invoices i
                JOIN billing_periods p ON p.id = i.period_id
                JOIN room_tenancies t ON t.id = p.tenancy_id
                JOIN contracts c ON c.id = t.rental_contract_id
                LEFT JOIN (
                    SELECT pm.invoice_id, COALESCE(SUM(pm.amount), 0) AS paid
                    FROM payments pm
                    WHERE pm.host_id = :hostId AND pm.status = 'CONFIRMED'
                    GROUP BY pm.invoice_id
                ) pay ON pay.invoice_id = i.id
                WHERE c.host_id = :hostId
                  AND c.id = :rentalContractId
                  AND i.lifecycle = 'ISSUED'
                  AND i.issued_snapshot IS NOT NULL
                ORDER BY p.from_date ASC, i.due_date ASC
                """;

        List<?> rows = entities.createNativeQuery(sql)
                .setParameter("hostId", hostId)
                .setParameter("rentalContractId", rentalContractId)
                .getResultList();

        BigDecimal totalDebt = BigDecimal.ZERO;
        List<UnpaidInvoiceSummaryResponse> unpaidInvoices = new ArrayList<>();

        for (Object item : rows) {
            var row = (Object[]) item;
            BigDecimal total = extractTotal(row[5]);
            BigDecimal paid = row[6] == null ? BigDecimal.ZERO : new BigDecimal(row[6].toString());
            BigDecimal remaining = total.subtract(paid);
            if (remaining.signum() > 0) {
                totalDebt = totalDebt.add(remaining);
                String paymentStatus = paid.signum() <= 0 ? "UNPAID" : "PARTIALLY_PAID";
                unpaidInvoices.add(UnpaidInvoiceSummaryResponse.builder()
                        .invoiceId(toUuid(row[0]))
                        .invoiceNumber(row[1] != null ? row[1].toString() : null)
                        .periodFrom(toLocalDate(row[2]))
                        .periodTo(toLocalDate(row[3]))
                        .dueDate(toLocalDate(row[4]))
                        .totalAmount(total)
                        .paidAmount(paid)
                        .remainingAmount(remaining)
                        .paymentStatus(paymentStatus)
                        .build());
            }
        }

        return new ContractDebtSummary(totalDebt, unpaidInvoices);
    }

    /**
     * Tính số tiền cọc thực tế đang giữ (received - refunded) từ Sổ thu chi (cash_entries),
     * bao gồm cả giao dịch thu cọc trực tiếp của hợp đồng thuê và giao dịch chuyển tiếp từ hợp đồng đặt cọc.
     */
    public BigDecimal calculateActualDepositHeld(UUID hostId, UUID rentalContractId, UUID convertedFromDepositId) {
        if (hostId == null || rentalContractId == null) {
            return BigDecimal.ZERO;
        }
        String sql = """
                SELECT
                  COALESCE(SUM(CASE WHEN ce.correction_kind = 'REVERSAL' THEN -ce.amount ELSE ce.amount END)
                    FILTER (WHERE ce.origin = 'DEPOSIT_RECEIPT'
                      AND (ce.rental_contract_id = :rentalContractId
                           OR (CAST(:depositId AS uuid) IS NOT NULL AND ce.deposit_id = CAST(:depositId AS uuid)))), 0)
                  -
                  COALESCE(SUM(CASE WHEN ce.correction_kind = 'REVERSAL' THEN -ce.amount ELSE ce.amount END)
                    FILTER (WHERE ce.origin = 'DEPOSIT_REFUND'
                      AND (
                        (CAST(:depositId AS uuid) IS NOT NULL AND ce.deposit_id = CAST(:depositId AS uuid))
                        OR ce.settlement_id IN (SELECT tr.id FROM termination_records tr WHERE tr.rental_contract_id = :rentalContractId)
                      )), 0)
                FROM cash_entries ce
                WHERE ce.host_id = :hostId
                """;

        Object result = entities.createNativeQuery(sql)
                .setParameter("hostId", hostId)
                .setParameter("rentalContractId", rentalContractId)
                .setParameter("depositId", convertedFromDepositId)
                .getSingleResult();

        if (result == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal held = new BigDecimal(result.toString());
        return held.signum() > 0 ? held : BigDecimal.ZERO;
    }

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

    private static UUID toUuid(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof UUID u) {
            return u;
        }
        return UUID.fromString(value.toString());
    }
}
