package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ConflictException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

@Repository
@RequiredArgsConstructor
public class CashLedgerWriteRepository {
    private final EntityManager entities;

    public record Obligation(BigDecimal limit, UUID roomId) {}
    public record DepositTarget(BigDecimal limit, UUID roomId, String contractNumber, String roomName, String status) {}

    public UUID confirm(UUID host, String operation, String key, String body, Supplier<UUID> write) {
        int inserted = request("""
                INSERT INTO cash_confirmation_requests(host_id,operation,request_key,request_body)
                VALUES (:host,:operation,:key,cast(:body AS jsonb))
                ON CONFLICT DO NOTHING
                """, host, operation, key).setParameter("body", body).executeUpdate();
        if (inserted == 0) {
            List<?> results = request("""
                    SELECT entry_id FROM cash_confirmation_requests
                    WHERE host_id=:host AND operation=:operation AND request_key=:key
                      AND request_body=cast(:body AS jsonb)
                    """, host, operation, key).setParameter("body", body).getResultList();
            if (results.isEmpty()) throw new ConflictException("Idempotency-Key đã được dùng cho yêu cầu khác.");
            return toUuid(results.getFirst());
        }
        UUID result = write.get();
        entities.flush();
        request("""
                UPDATE cash_confirmation_requests SET entry_id=:entry
                WHERE host_id=:host AND operation=:operation AND request_key=:key
                """, host, operation, key).setParameter("entry", result).executeUpdate();
        return result;
    }

    private jakarta.persistence.Query request(String sql, UUID host, String operation, String key) {
        return entities.createNativeQuery(sql).setParameter("host", host)
                .setParameter("operation", operation).setParameter("key", key);
    }

    public Obligation deposit(UUID host, UUID id) {
        return obligation("""
                SELECT d.amount_required,d.room_id FROM deposit_contracts d JOIN contracts c ON c.id=d.id
                WHERE c.host_id=:host AND d.id=:id FOR UPDATE OF d
                """, host, id);
    }

    public Obligation settlement(UUID host, UUID id) {
        return obligation("""
                SELECT t.refund_due,
                    (SELECT r.room_id FROM room_tenancies r WHERE r.rental_contract_id=t.rental_contract_id
                       AND r.from_date<=t.ended_at ORDER BY r.from_date DESC,r.id LIMIT 1)
                FROM termination_records t JOIN contracts c ON c.id=t.rental_contract_id
                WHERE c.host_id=:host AND t.id=:id AND t.status IN ('CONFIRMED','SETTLED') FOR UPDATE OF t
                """, host, id);
    }

    private Obligation obligation(String sql, UUID host, UUID id) {
        List<?> rows = entities.createNativeQuery(sql).setParameter("host", host).setParameter("id", id).getResultList();
        if (rows.isEmpty()) throw new ResourceNotFoundException("Không tìm thấy chứng từ trong phạm vi quản lý.");
        var row = (Object[]) rows.getFirst();
        return new Obligation((BigDecimal) row[0], (UUID) row[1]);
    }

    public DepositTarget depositTarget(UUID host, UUID id) {
        return depositTargetQuery("""
                SELECT d.amount_required, d.room_id, c.contract_number, COALESCE(r.name, r.code), d.status
                FROM deposit_contracts d
                JOIN contracts c ON c.id = d.id
                JOIN rooms r ON r.id = d.room_id
                WHERE c.host_id = :host AND d.id = :id
                FOR UPDATE OF d
                """, host, id);
    }

    public DepositTarget rentalDepositTarget(UUID host, UUID id) {
        return depositTargetQuery("""
                SELECT rc.deposit_required,
                       (SELECT rt.room_id FROM room_tenancies rt WHERE rt.rental_contract_id = rc.id
                        ORDER BY rt.from_date DESC, rt.id DESC LIMIT 1),
                       c.contract_number,
                       (SELECT COALESCE(r.name, r.code) FROM rooms r WHERE r.id = (
                           SELECT rt.room_id FROM room_tenancies rt WHERE rt.rental_contract_id = rc.id
                           ORDER BY rt.from_date DESC, rt.id DESC LIMIT 1)),
                       rc.status
                FROM rental_contracts rc
                JOIN contracts c ON c.id = rc.id
                WHERE c.host_id = :host AND rc.id = :id
                FOR UPDATE OF rc
                """, host, id);
    }

    public DepositTarget settlementTarget(UUID host, UUID id) {
        return depositTargetQuery("""
                SELECT t.refund_due,
                       (SELECT r0.room_id FROM room_tenancies r0 WHERE r0.rental_contract_id = t.rental_contract_id
                        AND r0.from_date <= t.ended_at ORDER BY r0.from_date DESC, r0.id DESC LIMIT 1),
                       c.contract_number,
                       (SELECT COALESCE(r.name, r.code) FROM rooms r WHERE r.id = (
                           SELECT r0.room_id FROM room_tenancies r0 WHERE r0.rental_contract_id = t.rental_contract_id
                           AND r0.from_date <= t.ended_at ORDER BY r0.from_date DESC, r0.id DESC LIMIT 1)),
                       t.status
                FROM termination_records t
                JOIN contracts c ON c.id = t.rental_contract_id
                WHERE c.host_id = :host AND t.id = :id AND t.status IN ('CONFIRMED', 'SETTLED')
                FOR UPDATE OF t
                """, host, id);
    }

    private DepositTarget depositTargetQuery(String sql, UUID host, UUID id) {
        List<?> rows = entities.createNativeQuery(sql).setParameter("host", host).setParameter("id", id).getResultList();
        if (rows.isEmpty()) throw new ResourceNotFoundException("Không tìm thấy chứng từ trong phạm vi quản lý.");
        var row = (Object[]) rows.getFirst();
        return new DepositTarget((BigDecimal) row[0], toUuid(row[1]), (String) row[2], (String) row[3], (String) row[4]);
    }

    public BigDecimal confirmedByOrigin(UUID host, String column, UUID id, String origin) {
        return (BigDecimal) entities.createNativeQuery("""
                SELECT coalesce(sum(CASE WHEN correction_kind='REVERSAL' THEN -amount ELSE amount END),0)
                FROM cash_entries WHERE host_id=:host AND
                """ + column + "=:id AND origin=:origin")
                .setParameter("host", host)
                .setParameter("id", id)
                .setParameter("origin", origin)
                .getSingleResult();
    }

    public void markSettlementSettled(UUID host, UUID settlementId) {
        entities.createNativeQuery("""
                UPDATE termination_records
                SET status = 'SETTLED'
                WHERE id = :id AND status = 'CONFIRMED'
                  AND EXISTS (SELECT 1 FROM contracts c WHERE c.id = termination_records.rental_contract_id AND c.host_id = :host)
                """)
                .setParameter("id", settlementId)
                .setParameter("host", host)
                .executeUpdate();
    }

    public CashEntry.Classification depositCategory(String code) {
        var rows = entities.createNativeQuery("""
                SELECT direction, default_affects_profit FROM cash_categories WHERE code = :code AND active = TRUE
                """).setParameter("code", code).getResultList();
        if (rows.isEmpty()) {
            return new CashEntry.Classification("DEPOSIT_REFUND".equals(code) ? "OUT" : "IN", code, code, false);
        }
        var row = (Object[]) rows.getFirst();
        return new CashEntry.Classification((String) row[0], code, code, (boolean) row[1]);
    }
    public BigDecimal confirmed(UUID host, UUID id, boolean refund) {
        String column = refund ? "settlement_id" : "deposit_id";
        String origin = refund ? "DEPOSIT_REFUND" : "DEPOSIT_RECEIPT";
        return confirmedByOrigin(host, column, id, origin);
    }

    public record ManualCategoryRow(String code, String name, String direction, boolean affectsProfit) {}

    public List<ManualCategoryRow> listActiveManualCategories() {
        List<?> rows = entities.createNativeQuery("""
                SELECT code, name, direction, default_affects_profit
                FROM cash_categories
                WHERE active = TRUE AND code NOT IN ('DEPOSIT_RECEIPT', 'DEPOSIT_REFUND', 'BUSINESS_REVENUE')
                ORDER BY direction, name
                """).getResultList();
        return rows.stream().map(r -> {
            var row = (Object[]) r;
            return new ManualCategoryRow((String) row[0], (String) row[1], (String) row[2], (boolean) row[3]);
        }).toList();
    }

    public BigDecimal availableBalance(UUID host, UUID sourceId) {
        Object result = entities.createNativeQuery("""
                SELECT COALESCE(SUM(CASE WHEN e.direction = 'IN' THEN e.amount ELSE -e.amount END), 0)
                FROM cash_entries e
                LEFT JOIN payments p ON p.id = COALESCE(e.payment_id, e.adjusted_payment_id) AND p.host_id = e.host_id
                WHERE e.host_id = :host
                  AND e.source_id = :sourceId
                  AND e.amount > 0
                  AND (p.status = 'CONFIRMED'
                       OR (e.origin <> 'INVOICE_PAYMENT' AND e.payment_id IS NULL AND e.adjusted_payment_id IS NULL))
                """)
                .setParameter("host", host)
                .setParameter("sourceId", sourceId)
                .getSingleResult();
        return result == null ? BigDecimal.ZERO : new BigDecimal(result.toString());
    }

    public CashEntry.Classification category(String code) {
        var rows = entities.createNativeQuery("""
                SELECT direction,default_affects_profit FROM cash_categories WHERE code=:code AND active=TRUE
                """).setParameter("code", code).getResultList();
        if (rows.isEmpty() || List.of("DEPOSIT_RECEIPT", "DEPOSIT_REFUND").contains(code)) {
            throw new vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException("Danh mục thu chi thủ công không hợp lệ.");
        }
        var row = (Object[]) rows.getFirst();
        return new CashEntry.Classification((String) row[0], "MANUAL", code, (boolean) row[1]);
    }

    public CashEntry find(UUID host, UUID id) {
        return entryQuery(host, id).getResultList().stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Giao dịch không tồn tại trong phạm vi quản lý."));
    }

    public CashEntry entry(UUID host, UUID id) {
        return entryQuery(host, id).setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList().stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Giao dịch không tồn tại trong phạm vi quản lý."));
    }

    private jakarta.persistence.TypedQuery<CashEntry> entryQuery(UUID host, UUID id) {
        return entities.createQuery("""
                SELECT e FROM FundingCashEntry e WHERE e.hostId=:host AND e.id=:id
                  AND (e.adjustedPaymentId IS NULL OR EXISTS (
                      SELECT p.id FROM FundingPayment p WHERE p.id=e.adjustedPaymentId
                        AND p.hostId=:host AND p.status='CONFIRMED'))
                """, CashEntry.class).setParameter("host", host).setParameter("id", id);
    }

    public List<CashEntry> transfer(UUID host, UUID transferId) {
        return entities.createQuery("""
                SELECT e FROM FundingCashEntry e WHERE e.hostId=:host AND e.transferId=:id ORDER BY e.id
                """, CashEntry.class).setParameter("host", host).setParameter("id", transferId)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
    }

    public boolean reversed(UUID host, UUID id) {
        return !entities.createQuery("""
                SELECT e.id FROM FundingCashEntry e WHERE e.hostId=:host AND e.adjustsId=:id
                    AND e.correctionKind='REVERSAL'
                """, UUID.class).setParameter("host", host).setParameter("id", id)
                .setMaxResults(1).getResultList().isEmpty();
    }

    public UUID insert(CashEntry entry) {
        entities.persist(entry);
        return entry.getId();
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
}

