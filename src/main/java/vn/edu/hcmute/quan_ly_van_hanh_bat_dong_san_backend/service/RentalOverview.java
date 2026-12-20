package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RentalContractItemResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.RentalContractRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RentalOverview {
    private final NamedParameterJdbcTemplate jdbc;
    private final RentalContractRepository contracts;

    public record Filter(String keyword, UUID buildingId, LocalDate from, LocalDate to, String dateField,
                         String payment, RentalStatus status, String focus, String sort, String direction,
                         Integer page, Integer size) {}

    public record Amounts(BigDecimal received, BigDecimal refunded) {}

    public record Result(List<RentalContractItemResponse> content, long totalElements, long totalPages,
                         int page, int size, LocalDate today, Map<String, Object> summary,
                         List<Map<String, Object>> buildings, Map<UUID, Amounts> balances) {}

    private static final String BASE = """
        WITH direct_cash AS (
          SELECT rental_contract_id AS cid,
            sum(CASE WHEN correction_kind='REVERSAL' THEN -amount ELSE amount END)
              FILTER (WHERE origin='DEPOSIT_RECEIPT') AS received
          FROM cash_entries
          WHERE host_id=:host AND rental_contract_id IS NOT NULL
          GROUP BY rental_contract_id
        ), deposit_cash AS (
          SELECT deposit_id AS did,
            sum(CASE WHEN correction_kind='REVERSAL' THEN -amount ELSE amount END)
              FILTER (WHERE origin='DEPOSIT_RECEIPT') AS received,
            sum(CASE WHEN correction_kind='REVERSAL' THEN -amount ELSE amount END)
              FILTER (WHERE origin='DEPOSIT_REFUND') AS refunded
          FROM cash_entries
          WHERE host_id=:host AND deposit_id IS NOT NULL
          GROUP BY deposit_id
        ), settlement_cash AS (
          SELECT tr.rental_contract_id AS cid,
            sum(CASE WHEN ce.correction_kind='REVERSAL' THEN -ce.amount ELSE ce.amount END)
              FILTER (WHERE ce.origin='DEPOSIT_REFUND') AS refunded
          FROM termination_records tr
          JOIN cash_entries ce ON ce.settlement_id = tr.id AND ce.host_id = :host
          GROUP BY tr.rental_contract_id
        ), amounts AS (
          SELECT rc.id, rc.status, rc.start_date, rc.end_date, rc.deposit_required, c.created_at,
                 coalesce(ct.rent, 0) AS current_rent,
                 coalesce(dc.received, 0) + coalesce(dpc.received, 0) AS received,
                 coalesce(sc.refunded, 0) + coalesce(dpc.refunded, 0) AS refunded
          FROM contracts c
          JOIN rental_contracts rc ON rc.id = c.id
          JOIN customers u ON u.id = c.customer_id
          LEFT JOIN LATERAL (
            SELECT t.room_id, t.rent
            FROM room_tenancies t
            WHERE t.rental_contract_id = rc.id
            ORDER BY CASE WHEN t.to_date IS NULL OR t.to_date = rc.end_date THEN 0 ELSE 1 END,
                     t.from_date DESC, t.id DESC
            LIMIT 1
          ) ct ON TRUE
          LEFT JOIN rooms r ON r.id = ct.room_id
          LEFT JOIN floors f ON f.id = r.floor_id
          LEFT JOIN direct_cash dc ON dc.cid = rc.id
          LEFT JOIN deposit_cash dpc ON dpc.did = rc.deposit_id
          LEFT JOIN settlement_cash sc ON sc.cid = rc.id
          WHERE c.host_id = :host
        """;

    private static final String METRICS = """
        ), totals AS (
          SELECT *,
            greatest(deposit_required - received + refunded, 0) AS remaining,
            status='ACTIVE' AND end_date >= :today AND end_date <= :until AS expiring,
            status='ACTIVE' AND end_date < :today AS overdue
          FROM amounts
        ), filtered AS (SELECT * FROM totals WHERE true
        """;

    private static final String SUMMARY = """
        SELECT count(*) AS total,
          count(*) FILTER (WHERE status='ACTIVE') AS active,
          count(*) FILTER (WHERE status='DRAFT') AS draft,
          count(*) FILTER (WHERE status='TERMINATED') AS terminated,
          count(*) FILTER (WHERE expiring) AS expiring,
          count(*) FILTER (WHERE overdue) AS overdue,
          count(*) FILTER (WHERE status='ACTIVE' AND deposit_required > 0 AND remaining > 0) AS outstanding,
          coalesce(sum(current_rent) FILTER (WHERE status='ACTIVE'), 0) AS monthly_rent,
          coalesce(sum(remaining) FILTER (WHERE status='ACTIVE' AND deposit_required > 0), 0) AS missing
        FROM filtered
        """;

    private static String fold(String expression) {
        return "translate(lower(" + expression + "),"
                + "'àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ',"
                + "'aaaaaaaaaaaaaaaaaeeeeeeeeeeeiiiiiooooooooooooooooouuuuuuuuuuuyyyyyd')";
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Result search(UUID host, Filter q) {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        Map<String, Object> args = new HashMap<>(Map.of(
                "host", host,
                "today", today,
                "until", today.plusDays(30)
        ));
        var sql = new StringBuilder(BASE);
        if (q.buildingId != null) {
            sql.append(" AND f.building_id = :building");
            args.put("building", q.buildingId);
        }
        if (q.keyword != null && !q.keyword.isBlank()) {
            String fields = "concat_ws(' ', c.contract_number, r.code, r.name, u.full_name, u.phone,"
                    + " c.party_snapshot->>'customerName', c.party_snapshot->>'phone')";
            sql.append(" AND strpos(").append(fold(fields)).append(",").append(fold("CAST(:keyword AS text)")).append(") > 0");
            args.put("keyword", q.keyword.strip());
        }
        String dateCol = "startDate".equals(q.dateField) ? "rc.start_date" : "rc.end_date";
        if (q.from != null) {
            sql.append(" AND ").append(dateCol).append(" >= :startDate");
            args.put("startDate", q.from);
        }
        if (q.to != null) {
            sql.append(" AND ").append(dateCol).append(" <= :endDate");
            args.put("endDate", q.to);
        }
        sql.append(METRICS).append(switch (Objects.toString(q.payment, "")) {
            case "unpaid" -> " AND deposit_required > 0 AND received = 0 AND refunded = 0";
            case "partial" -> " AND deposit_required > 0 AND received > 0 AND refunded = 0 AND remaining > 0";
            case "paid" -> " AND remaining = 0 AND refunded = 0";
            case "refunded" -> " AND refunded > 0";
            default -> "";
        }).append(") ");

        var summary = jdbc.queryForMap(sql + SUMMARY, args);
        var buildings = jdbc.queryForList("""
            SELECT DISTINCT b.id, b.name
            FROM buildings b
            JOIN floors f ON f.building_id = b.id
            JOIN rooms r ON r.floor_id = f.id
            JOIN room_tenancies t ON t.room_id = r.id
            JOIN contracts c ON c.id = t.rental_contract_id
            WHERE c.host_id = :host
            ORDER BY b.name, b.id
            """, args);

        String bucket = switch (Objects.toString(q.focus, "")) {
            case "expiring" -> "expiring";
            case "overdue" -> "overdue";
            case "outstanding" -> "outstanding";
            default -> q.status == null ? "total" : q.status.name().toLowerCase(Locale.ROOT);
        };

        sql.append("SELECT id, received, refunded FROM filtered ");
        switch (bucket) {
            case "expiring", "overdue" -> sql.append("WHERE ").append(bucket);
            case "outstanding" -> sql.append("WHERE status='ACTIVE' AND deposit_required > 0 AND remaining > 0");
            case "total" -> { }
            default -> {
                sql.append("WHERE status = :status");
                args.put("status", q.status.name());
            }
        }

        String sortCol = switch (Objects.toString(q.sort, "")) {
            case "endDate" -> "end_date";
            case "rent" -> "current_rent";
            case "depositRequired" -> "deposit_required";
            default -> "created_at";
        };
        int size = q.size != null && (q.size == 30 || q.size == 50) ? q.size : 15;
        long total = ((Number) summary.get(bucket)).longValue();
        long pages = (total + size - 1) / size;
        int page = (int) Math.min(Math.max(0, pages - 1), Math.max(0, q.page == null ? 0 : q.page));
        args.put("limit", size);
        args.put("offset", (long) page * size);
        sql.append(" ORDER BY ").append(sortCol).append("asc".equals(q.direction) ? " ASC" : " DESC")
                .append(", id DESC LIMIT :limit OFFSET :offset");

        Map<UUID, Amounts> balances = new LinkedHashMap<>();
        jdbc.query(sql.toString(), args, rs -> {
            balances.put(
                    rs.getObject("id", UUID.class),
                    new Amounts(rs.getBigDecimal("received"), rs.getBigDecimal("refunded"))
            );
        });

        List<RentalContractItemResponse> content = balances.isEmpty()
                ? List.of()
                : mapOrderedContent(host, balances.keySet());

        return new Result(content, total, pages, page, size, today, summary, buildings, balances);
    }

    private List<RentalContractItemResponse> mapOrderedContent(UUID host, Set<UUID> orderedIds) {
        var indexed = contracts.findOverviewByHostIdAndIdIn(host, orderedIds).stream()
                .collect(Collectors.toMap(RentalContract::getId, Function.identity()));
        return orderedIds.stream()
                .map(indexed::get)
                .filter(Objects::nonNull)
                .map(RentalContractItemResponse::from)
                .toList();
    }
}
