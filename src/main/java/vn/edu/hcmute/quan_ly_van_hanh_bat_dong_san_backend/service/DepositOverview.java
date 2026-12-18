package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.DepositContractResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DepositContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DepositStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.DepositContractRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DepositOverview {
    private final NamedParameterJdbcTemplate jdbc;
    private final DepositContractRepository contracts;

    public record Filter(String keyword, UUID buildingId, LocalDate from, LocalDate to, String dateField,
                         String payment, DepositStatus status, String focus, String sort, String direction,
                         Integer page, Integer size) {}
    public record Amounts(BigDecimal received, BigDecimal refunded) {}
    public record Result(List<DepositContractResponse> content, long totalElements, long totalPages,
                         int page, int size, LocalDate today, Map<String,Object> summary,
                         List<Map<String,Object>> buildings, Map<UUID,Amounts> balances) {}

    private static final String BASE = """
        WITH cash AS (
          SELECT deposit_id,
            sum(CASE WHEN correction_kind='REVERSAL' THEN -amount ELSE amount END)
              FILTER (WHERE origin='DEPOSIT_RECEIPT') AS received,
            sum(CASE WHEN correction_kind='REVERSAL' THEN -amount ELSE amount END)
              FILTER (WHERE origin='DEPOSIT_REFUND') AS refunded
          FROM cash_entries WHERE host_id=:host AND deposit_id IS NOT NULL GROUP BY deposit_id
        ), amounts AS (
          SELECT d.id, d.status, d.reserved_from, d.move_in_date, d.amount_required, c.created_at,
                 coalesce(cash.received,0) received, coalesce(cash.refunded,0) refunded
          FROM contracts c JOIN deposit_contracts d ON d.id=c.id
          JOIN rooms r ON r.id=d.room_id JOIN floors f ON f.id=r.floor_id
          JOIN customers u ON u.id=c.customer_id LEFT JOIN cash ON cash.deposit_id=d.id
          WHERE c.host_id=:host
        """;
    private static final String METRICS = """
        ), totals AS (
          SELECT *, greatest(amount_required-received+refunded,0) AS remaining,
            status='RESERVED' AND move_in_date>=:today AND move_in_date<:until AS upcoming,
            status='RESERVED' AND move_in_date<:today AS overdue
          FROM amounts
        ), filtered AS (SELECT * FROM totals WHERE true
        """;
    private static final String SUMMARY = """
        SELECT count(*) AS total,
          count(*) FILTER (WHERE status='DRAFT') AS draft,
          count(*) FILTER (WHERE status='RESERVED') AS reserved,
          count(*) FILTER (WHERE status='CONVERTED') AS converted,
          count(*) FILTER (WHERE status='CANCELLED') AS cancelled,
          count(*) FILTER (WHERE upcoming) AS upcoming,
          count(*) FILTER (WHERE overdue) AS overdue,
          count(*) FILTER (WHERE status='RESERVED' AND remaining>0) AS outstanding,
          coalesce(sum(amount_required) FILTER (WHERE status='RESERVED'),0) AS required,
          coalesce(sum(remaining) FILTER (WHERE status='RESERVED'),0) AS missing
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
        Map<String,Object> args = new HashMap<>(Map.of("host",host,"today",today,"until",today.plusDays(7)));
        var sql = new StringBuilder(BASE);
        if (q.buildingId != null) {
            sql.append(" AND f.building_id=:building");
            args.put("building",q.buildingId);
        }
        if (q.keyword != null && !q.keyword.isBlank()) {
            String fields = "concat_ws(' ',c.contract_number,r.code,r.name,u.full_name,u.phone,"
                    + "c.party_snapshot->>'customerName',c.party_snapshot->>'phone')";
            sql.append(" AND strpos(").append(fold(fields)).append(",").append(fold("CAST(:keyword AS text)")).append(")>0");
            args.put("keyword",q.keyword.strip());
        }
        String date = "reservedFrom".equals(q.dateField) ? "d.reserved_from" : "d.move_in_date";
        if (q.from != null) { sql.append(" AND ").append(date).append(">=:startDate"); args.put("startDate",q.from); }
        if (q.to != null) { sql.append(" AND ").append(date).append("<=:endDate"); args.put("endDate",q.to); }
        sql.append(METRICS).append(switch (Objects.toString(q.payment,"")) {
            case "unpaid" -> " AND received=0 AND refunded=0";
            case "partial" -> " AND received>0 AND refunded=0 AND remaining>0";
            case "paid" -> " AND remaining=0 AND refunded=0";
            case "refunded" -> " AND refunded>0";
            default -> "";
        }).append(") ");
        var summary = jdbc.queryForMap(sql + SUMMARY,args);
        var buildings = jdbc.queryForList("""
            SELECT DISTINCT b.id, b.name FROM buildings b JOIN floors f ON f.building_id=b.id
            JOIN rooms r ON r.floor_id=f.id JOIN deposit_contracts d ON d.room_id=r.id
            JOIN contracts c ON c.id=d.id WHERE c.host_id=:host ORDER BY b.name,b.id
            """,args);
        String bucket = switch (Objects.toString(q.focus,"")) {
            case "upcoming" -> "upcoming";
            case "overdue" -> "overdue";
            case "outstanding" -> "outstanding";
            default -> q.status == null ? "total" : q.status.name().toLowerCase(Locale.ROOT);
        };
        sql.append("SELECT id, received, refunded FROM filtered ");
        switch (bucket) {
            case "upcoming", "overdue" -> sql.append("WHERE ").append(bucket);
            case "outstanding" -> sql.append("WHERE status='RESERVED' AND remaining>0");
            case "total" -> { }
            default -> { sql.append("WHERE status=:status"); args.put("status",q.status.name()); }
        }
        String sort = switch (Objects.toString(q.sort,"")) {
            case "reservedFrom" -> "reserved_from";
            case "moveInDate" -> "move_in_date";
            case "amountRequired" -> "amount_required";
            default -> "created_at";
        };
        int size = q.size != null && (q.size == 30 || q.size == 50) ? q.size : 15;
        long total = ((Number)summary.get(bucket)).longValue();
        long pages = (total + size - 1) / size;
        int page = (int)Math.min(Math.max(0, pages - 1), Math.max(0, q.page == null ? 0 : q.page));
        args.put("limit",size);
        args.put("offset",(long)page * size);
        sql.append(" ORDER BY ").append(sort).append("asc".equals(q.direction) ? " ASC" : " DESC")
                .append(", id DESC LIMIT :limit OFFSET :offset");
        Map<UUID,Amounts> balances = new LinkedHashMap<>();
        jdbc.query(sql.toString(),args,rs -> {
            balances.put(rs.getObject("id",UUID.class),new Amounts(rs.getBigDecimal("received"),rs.getBigDecimal("refunded")));
        });
        var indexed = contracts.findByHost_IdAndIdIn(host, balances.keySet()).stream()
                .collect(Collectors.toMap(DepositContract::getId, Function.identity()));
        var content = balances.keySet().stream().map(id -> DepositContractResponse.from(indexed.get(id))).toList();
        return new Result(content,total,pages,page,size,today,summary,buildings,balances);
    }
}
