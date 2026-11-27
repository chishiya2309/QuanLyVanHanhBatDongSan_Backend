package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CashLedgerFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinancialLedgerFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerDetailResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerPage;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CashLedgerSummary;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.FundingFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ResourceNotFoundException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.SecurityAuditLog;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashEntryAttachmentJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashEntryJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashLedgerRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.SecurityAuditLogJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CashLedgerQueryService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.FileStorageService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class CashLedgerQueryServiceImpl implements CashLedgerQueryService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String EMPTY_NO_DATA = "Chưa có giao dịch thu chi nào được ghi nhận trong sổ quỹ";
    private static final String EMPTY_NO_MATCH = "Không tìm thấy giao dịch thu chi nào phù hợp với bộ lọc";
    private static final String FORBIDDEN_MESSAGE = "Bạn không có quyền truy cập vào sổ thu chi này";
    private static final Set<String> VALID_DIRECTIONS = Set.of("IN", "OUT");
    private static final Set<String> VALID_ORIGINS = Set.of(
            "INVOICE_PAYMENT", "DEPOSIT_RECEIPT", "DEPOSIT_REFUND", "MANUAL", "REVERSAL", "INTERNAL_TRANSFER");

    private final EntityManager entities;
    private final CashEntryJpaRepository entryRepo;
    private final CashEntryAttachmentJpaRepository attachmentRepo;
    private final SecurityAuditLogJpaRepository auditLogRepo;
    private final FundingSourceRepository sourceRepo;
    private final CashLedgerRepository legacyLedgerRepo;
    private final FileStorageService fileStorageService;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    private static final String BASE_CTE = """
            WITH filtered AS (
                SELECT e.*, p.method AS payment_method, p.invoice_id AS payment_invoice_id,
                    g.name AS category_name,
                    s.name AS source_name, s.type AS source_type,
                    a.name AS area_name, b.name AS building_name, r.code AS room_code,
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
                LEFT JOIN funding_sources s ON s.id=e.source_id AND s.host_id=e.host_id
                LEFT JOIN areas a ON a.id=e.area_id AND a.host_id=e.host_id
                LEFT JOIN buildings b ON b.id=e.building_id AND b.area_id=a.id
                LEFT JOIN rooms r ON r.id=e.room_id
                WHERE e.host_id=:host AND e.occurred_at>=:start AND e.occurred_at<:end
                  AND e.amount>0
                  AND (p.status='CONFIRMED'
                       OR (e.origin<>'INVOICE_PAYMENT' AND e.payment_id IS NULL AND e.adjusted_payment_id IS NULL))
            )
            """;

    @Override
    @Transactional(readOnly = true)
    public CashLedgerPage searchEntries(SessionIdentity identity, CashLedgerFilter request, int page, int size,
                                        FinancialLedgerFilter financial) {
        UUID hostId = identity.principal().hostId();
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new BadRequestException("Phân trang không hợp lệ.");
        }
        CashLedgerFilter filter = validateAndNormalizeFilter(identity, hostId, request, financial);

        Instant start = filter.fromDate().atStartOfDay(ZONE).toInstant();
        Instant end = filter.toDate().plusDays(1).atStartOfDay(ZONE).toInstant();

        boolean includeTransfersInSummary = filter.sourceId() != null || "INTERNAL_TRANSFER".equals(filter.origin());
        String transferFilter = includeTransfersInSummary ? "true" : "e.origin<>'INTERNAL_TRANSFER'";
        String sourceTable = (financial != null && financial.active()) ? "classified" : "filtered";

        String summarySql = """
                SELECT count(*),
                    coalesce(sum(e.contribution) FILTER (WHERE e.report_direction='IN' AND %s), 0),
                    coalesce(sum(e.contribution) FILTER (WHERE e.report_direction='OUT' AND %s), 0),
                    coalesce(sum(e.contribution) FILTER (WHERE e.affects_profit=true AND e.report_direction='IN'), 0),
                    coalesce(sum(e.contribution) FILTER (WHERE e.affects_profit=true AND e.report_direction='OUT'), 0)
                    %s
                FROM %s e
                """.formatted(transferFilter, transferFilter,
                (financial != null && financial.active()) ? ", coalesce(sum(e.contribution), 0)" : "",
                sourceTable);

        Object[] aggRow = (Object[]) buildFilteredQuery(summarySql, "", hostId, filter, start, end, financial)
                .getSingleResult();

        long totalElements = ((Number) aggRow[0]).longValue();
        BigDecimal totalIncome = decimal(aggRow[1]);
        BigDecimal totalExpense = decimal(aggRow[2]);
        BigDecimal netCashFlow = totalIncome.subtract(totalExpense);
        BigDecimal estimatedProfit = decimal(aggRow[3]).subtract(decimal(aggRow[4]));
        BigDecimal totalContribution = (financial != null && financial.active()) ? decimal(aggRow[5]) : null;
        CashLedgerSummary summary = new CashLedgerSummary(totalIncome, totalExpense, netCashFlow, estimatedProfit);

        if (totalElements == 0) {
            boolean hasAny = entryRepo.existsByHostId(hostId);
            String emptyState = hasAny ? "NO_MATCH" : "NO_DATA";
            String emptyMessage = hasAny ? EMPTY_NO_MATCH : EMPTY_NO_DATA;
            return new CashLedgerPage(List.of(), page, size, 0L, totalContribution,
                    CashLedgerSummary.zero(), emptyState, emptyMessage);
        }

        String itemsSql = """
                SELECT e.id, e.source_id, e.amount, e.direction, e.origin, e.category_code,
                    e.occurred_at, e.recorded_at, e.confirmed_at, e.confirmed_by,
                    coalesce(e.method, e.payment_method), e.area_id, e.building_id, e.room_id,
                    e.transfer_id, e.adjusts_id, e.correction_kind, e.deposit_id, e.settlement_id,
                    coalesce(e.payment_id, e.adjusted_payment_id), e.note,
                    e.report_direction, e.contribution,
                    CASE WHEN e.confirmed_by IS NOT NULL THEN 'HOST_CONFIRMED'
                         WHEN e.payment_id IS NOT NULL THEN 'PAYMENT_CONFIRMED'
                         ELSE 'LEGACY_LEDGER' END,
                    e.category_name, e.source_name, e.source_type,
                    e.area_name, e.building_name, e.room_code, e.affects_profit
                FROM %s e
                """.formatted(sourceTable);

        Query itemsQuery = buildFilteredQuery(itemsSql, " ORDER BY e.occurred_at DESC, e.id DESC",
                hostId, filter, start, end, financial);
        List<?> rows = itemsQuery.setFirstResult(page * size).setMaxResults(size).getResultList();

        List<UUID> entryIds = rows.stream().map(r -> toUuid(((Object[]) r)[0])).toList();
        Map<UUID, Long> attachmentCounts = fetchAttachmentCounts(hostId, entryIds);
        Map<UUID, List<UUID>> adjustmentsMap = fetchAdjustmentsMap(hostId, entryIds);

        List<CashLedgerPage.Entry> items = rows.stream().map(result -> {
            Object[] r = (Object[]) result;
            UUID id = toUuid(r[0]);
            List<UUID> adjustments = adjustmentsMap.getOrDefault(id, List.of());
            String correctionKind = (String) r[16];
            boolean isReversal = "REVERSAL".equals(correctionKind) || "REVERSAL".equals(r[4]);
            boolean isReversed = !adjustments.isEmpty();
            long attCount = attachmentCounts.getOrDefault(id, 0L);

            UUID areaId = toUuid(r[11]);
            UUID buildingId = toUuid(r[12]);
            UUID roomId = toUuid(r[13]);
            String areaName = (String) r[27];
            String buildingName = (String) r[28];
            String roomCode = (String) r[29];

            return new CashLedgerPage.Entry(
                    id, toUuid(r[1]), ((Number) r[2]).longValue(), (String) r[3], (String) r[4], (String) r[5],
                    instant(r[6]), instant(r[7]), instant(r[8]), toUuid(r[9]), (String) r[10],
                    areaId, buildingId, roomId, toUuid(r[14]), toUuid(r[15]), correctionKind,
                    toUuid(r[17]), toUuid(r[18]), toUuid(r[19]), (String) r[20], adjustments,
                    (String) r[21], ((Number) r[22]).longValue(), (String) r[23],
                    voucherCode(id, (String) r[4]), (String) r[24], (String) r[25], (String) r[26],
                    scopeLabel(areaId, areaName, buildingId, buildingName, roomId, roomCode),
                    areaName, buildingName, roomCode, Boolean.TRUE.equals(r[30]),
                    isReversal, isReversed, attCount > 0, attCount
            );
        }).toList();

        return new CashLedgerPage(items, page, size, totalElements, totalContribution, summary, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public CashLedgerDetailResponse getEntryDetail(SessionIdentity identity, UUID entryId) {
        UUID hostId = identity.principal().hostId();
        CashEntry entry = entryRepo.findByIdAndHostId(entryId, hostId).orElseGet(() -> {
            if (entryRepo.existsById(entryId)) {
                recordSecurityViolation(identity, "CASH_ENTRY", entryId,
                        "Host attempted cross-tenant access to cash_entry " + entryId);
                throw forbidden();
            }
            throw new ResourceNotFoundException("Không tìm thấy giao dịch thu chi.");
        });

        String categoryName = lookupSingleString("SELECT name FROM cash_categories WHERE code = :code", "code", entry.getCategoryCode());
        Object[] sourceRow = lookupSingleRow("SELECT name, type FROM funding_sources WHERE id = :id AND host_id = :host",
                entry.getSource().getId(), hostId);
        String sourceName = sourceRow != null ? (String) sourceRow[0] : null;
        String sourceType = sourceRow != null ? (String) sourceRow[1] : null;

        String areaName = entry.getAreaId() != null
                ? lookupSingleString("SELECT name FROM areas WHERE id = :id", "id", entry.getAreaId()) : null;
        String buildingName = entry.getBuildingId() != null
                ? lookupSingleString("SELECT name FROM buildings WHERE id = :id", "id", entry.getBuildingId()) : null;
        String roomCode = entry.getRoomId() != null
                ? lookupSingleString("SELECT code FROM rooms WHERE id = :id", "id", entry.getRoomId()) : null;
        String scopeLabel = scopeLabel(entry.getAreaId(), areaName, entry.getBuildingId(), buildingName, entry.getRoomId(), roomCode);

        UUID paymentId = entry.getPayment() != null ? entry.getPayment().getId() : entry.getAdjustedPaymentId();
        UUID invoiceId = null;
        String invoiceNumber = null;
        if (paymentId != null) {
            Object[] invRow = lookupInvoiceByPayment(paymentId, hostId);
            if (invRow != null) {
                invoiceId = toUuid(invRow[0]);
                invoiceNumber = (String) invRow[1];
            }
        }

        String profitWarning = null;
        if ("DEPOSIT_RECEIPT".equals(entry.getOrigin()) || "DEPOSIT_REFUND".equals(entry.getOrigin())) {
            profitWarning = "Dòng tiền ký quỹ - Không tính vào lợi nhuận kinh doanh";
        } else if ("INTERNAL_TRANSFER".equals(entry.getOrigin())) {
            profitWarning = "Điều chuyển nội bộ - Không tính vào lợi nhuận kinh doanh";
        }

        boolean isReversal = "REVERSAL".equals(entry.getCorrectionKind()) || "REVERSAL".equals(entry.getOrigin());
        UUID reversalEntryId = entryRepo.findFirstByHostIdAndAdjustsIdAndCorrectionKind(hostId, entry.getId(), "REVERSAL")
                .map(CashEntry::getId).orElse(null);
        boolean isReversed = reversalEntryId != null;

        UUID fromSourceId = null;
        String fromSourceName = null;
        UUID toSourceId = null;
        String toSourceName = null;
        if ("INTERNAL_TRANSFER".equals(entry.getOrigin()) && entry.getTransferId() != null) {
            List<CashEntry> legs = entryRepo.findByHostIdAndTransferIdOrderByDirectionAsc(hostId, entry.getTransferId());
            for (CashEntry leg : legs) {
                String legSourceName = leg.getSource() != null
                        ? lookupSingleString("SELECT name FROM funding_sources WHERE id = :id", "id", leg.getSource().getId())
                        : null;
                if ("OUT".equals(leg.getDirection())) {
                    fromSourceId = leg.getSource() != null ? leg.getSource().getId() : null;
                    fromSourceName = legSourceName;
                } else if ("IN".equals(leg.getDirection())) {
                    toSourceId = leg.getSource() != null ? leg.getSource().getId() : null;
                    toSourceName = legSourceName;
                }
            }
        }

        List<CashLedgerDetailResponse.AttachmentItem> attachments = attachmentRepo
                .findByHostIdAndEntryIdOrderByCreatedAtAsc(hostId, entryId)
                .stream()
                .map(att -> new CashLedgerDetailResponse.AttachmentItem(
                        att.getId(),
                        att.getFileName(),
                        att.getContentType(),
                        att.getFileSize(),
                        "/api/v1/cash-ledger/" + entryId + "/attachments/" + att.getId() + "/download?inline=true",
                        "/api/v1/cash-ledger/" + entryId + "/attachments/" + att.getId() + "/download?inline=false"
                ))
                .toList();

        return new CashLedgerDetailResponse(
                entry.getId(),
                voucherCode(entry.getId(), entry.getOrigin()),
                entry.getOccurredAt(),
                entry.getRecordedAt(),
                entry.getConfirmedAt(),
                entry.getConfirmedBy(),
                entry.getDirection(),
                entry.getAmount(),
                entry.getMethod(),
                entry.getCategoryCode(),
                categoryName,
                entry.getSource() != null ? entry.getSource().getId() : null,
                sourceName,
                sourceType,
                scopeLabel,
                entry.getAreaId(),
                areaName,
                entry.getBuildingId(),
                buildingName,
                entry.getRoomId(),
                roomCode,
                entry.isAffectsProfit(),
                entry.getOrigin(),
                entry.getNote(),
                profitWarning,
                invoiceId,
                invoiceNumber,
                entry.getDepositId(),
                entry.getSettlementId(),
                isReversal,
                isReversed,
                isReversal ? entry.getNote() : null,
                isReversal ? entry.getAdjustsId() : null,
                reversalEntryId,
                entry.getTransferId(),
                fromSourceId,
                fromSourceName,
                toSourceId,
                toSourceName,
                attachments
        );
    }

    @Override
    @Transactional(readOnly = true)
    public AttachmentResource downloadAttachment(SessionIdentity identity, UUID entryId, UUID attachmentId, boolean inline) {
        UUID hostId = identity.principal().hostId();
        if (entryRepo.findByIdAndHostId(entryId, hostId).isEmpty()) {
            if (entryRepo.existsById(entryId)) {
                recordSecurityViolation(identity, "CASH_ENTRY_ATTACHMENT", attachmentId,
                        "Host attempted cross-tenant attachment download for entry " + entryId);
                throw forbidden();
            }
            throw new ResourceNotFoundException("Không tìm thấy giao dịch thu chi.");
        }

        var attachment = attachmentRepo.findByIdAndEntryIdAndHostId(attachmentId, entryId, hostId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tệp chứng từ đính kèm."));

        if (attachment.getStorageKey().contains("..")) {
            throw new BadRequestException("Đường dẫn tệp chứng từ không hợp lệ.");
        }
        byte[] bytes = fileStorageService.readBytes(attachment.getStorageKey());
        return new AttachmentResource(
                new ByteArrayResource(bytes),
                attachment.getFileName(),
                attachment.getContentType(),
                attachment.getFileSize(),
                inline
        );
    }

    private CashLedgerFilter validateAndNormalizeFilter(SessionIdentity identity, UUID hostId,
                                                        CashLedgerFilter request, FinancialLedgerFilter financial) {
        LocalDate from = request.fromDate();
        LocalDate to = request.toDate();
        if (from == null && to == null) {
            YearMonth currentMonth = YearMonth.from(LocalDate.now(clock.withZone(ZONE)));
            from = currentMonth.atDay(1);
            to = currentMonth.atEndOfMonth();
        } else if (from == null || to == null || from.isAfter(to)) {
            throw new BadRequestException("Khoảng thời gian không hợp lệ. Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc");
        }
        if (from.getYear() < 1 || to.getYear() > 9999) {
            throw new BadRequestException("Khoảng thời gian không hợp lệ. Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc");
        }

        if (request.direction() != null && !VALID_DIRECTIONS.contains(request.direction())) {
            throw new BadRequestException("Hướng dòng tiền không hợp lệ.");
        }
        if (request.origin() != null && !VALID_ORIGINS.contains(request.origin())) {
            throw new BadRequestException("Nguồn phát sinh không hợp lệ.");
        }

        if (request.sourceId() != null && sourceRepo.findByIdAndHostId(request.sourceId(), hostId).isEmpty()) {
            if (sourceRepo.existsById(request.sourceId())) {
                recordSecurityViolation(identity, "FUNDING_SOURCE", request.sourceId(),
                        "Host attempted cross-tenant filter on funding_source " + request.sourceId());
                throw forbidden();
            }
            throw new ResourceNotFoundException("Nguồn tiền không tồn tại trong phạm vi quản lý.");
        }

        validatePropertyScope(identity, hostId, request.areaId(), request.buildingId(), request.roomId());

        if (!request.categoryCodes().isEmpty()) {
            legacyLedgerRepo.validateCategories(request.categoryCodes());
        }

        if (financial != null && financial.active()) {
            financial.validate();
            if (financial.financialCategoryCode() != null
                    && !CashLedgerRepository.UNASSIGNED.equals(financial.financialCategoryCode())) {
                legacyLedgerRepo.validateCategories(List.of(financial.financialCategoryCode()));
            }
        }

        return request.withDates(from, to);
    }

    private void validatePropertyScope(SessionIdentity identity, UUID hostId, UUID areaId, UUID buildingId, UUID roomId) {
        if (roomId != null) {
            boolean owns = !entities.createNativeQuery("""
                    SELECT 1 FROM rooms r JOIN floors f ON f.id=r.floor_id
                    JOIN buildings b ON b.id=f.building_id JOIN areas a ON a.id=b.area_id
                    WHERE a.host_id=:host AND r.id=:id
                    """).setParameter("host", hostId).setParameter("id", roomId).getResultList().isEmpty();
            if (!owns) {
                boolean exists = !entities.createNativeQuery("SELECT 1 FROM rooms WHERE id=:id")
                        .setParameter("id", roomId).getResultList().isEmpty();
                if (exists) {
                    recordSecurityViolation(identity, "ROOM", roomId, "Host attempted cross-tenant filter on room " + roomId);
                    throw forbidden();
                }
                throw new ResourceNotFoundException("Bất động sản không tồn tại trong phạm vi quản lý.");
            }
        }
        if (buildingId != null) {
            boolean owns = !entities.createNativeQuery("""
                    SELECT 1 FROM buildings b JOIN areas a ON a.id=b.area_id
                    WHERE a.host_id=:host AND b.id=:id
                    """).setParameter("host", hostId).setParameter("id", buildingId).getResultList().isEmpty();
            if (!owns) {
                boolean exists = !entities.createNativeQuery("SELECT 1 FROM buildings WHERE id=:id")
                        .setParameter("id", buildingId).getResultList().isEmpty();
                if (exists) {
                    recordSecurityViolation(identity, "BUILDING", buildingId, "Host attempted cross-tenant filter on building " + buildingId);
                    throw forbidden();
                }
                throw new ResourceNotFoundException("Bất động sản không tồn tại trong phạm vi quản lý.");
            }
        }
        if (areaId != null) {
            boolean owns = !entities.createNativeQuery("SELECT 1 FROM areas WHERE host_id=:host AND id=:id")
                    .setParameter("host", hostId).setParameter("id", areaId).getResultList().isEmpty();
            if (!owns) {
                boolean exists = !entities.createNativeQuery("SELECT 1 FROM areas WHERE id=:id")
                        .setParameter("id", areaId).getResultList().isEmpty();
                if (exists) {
                    recordSecurityViolation(identity, "AREA", areaId, "Host attempted cross-tenant filter on area " + areaId);
                    throw forbidden();
                }
                throw new ResourceNotFoundException("Bất động sản không tồn tại trong phạm vi quản lý.");
            }
        }
    }

    private Query buildFilteredQuery(String select, String tail, UUID hostId, CashLedgerFilter filter,
                                     Instant start, Instant end, FinancialLedgerFilter financial) {
        var params = new LinkedHashMap<String, Object>();
        params.put("host", hostId);
        params.put("start", start);
        params.put("end", end);

        var where = new StringBuilder(" WHERE true");
        if (filter.entryId() != null) {
            where.append(" AND e.id=:entryId");
            params.put("entryId", filter.entryId());
        }
        if (filter.direction() != null) {
            where.append(" AND e.direction=:direction");
            params.put("direction", filter.direction());
        }
        if (filter.sourceId() != null) {
            where.append(" AND e.source_id=:sourceId");
            params.put("sourceId", filter.sourceId());
        }
        if ("COMMON_EXPENSE".equalsIgnoreCase(filter.scopeType())) {
            where.append(" AND e.area_id IS NULL AND e.building_id IS NULL AND e.room_id IS NULL");
        } else {
            if (filter.areaId() != null) {
                where.append(" AND e.area_id=:areaId");
                params.put("areaId", filter.areaId());
            }
            if (filter.buildingId() != null) {
                where.append(" AND e.building_id=:buildingId");
                params.put("buildingId", filter.buildingId());
            }
            if (filter.roomId() != null) {
                where.append(" AND e.room_id=:roomId");
                params.put("roomId", filter.roomId());
            }
        }
        if (!filter.categoryCodes().isEmpty()) {
            where.append(" AND coalesce(e.category_code,'~') IN (:categories)");
            params.put("categories", filter.categoryCodes());
        }
        if (filter.origin() != null) {
            if ("REVERSAL".equals(filter.origin())) {
                where.append(" AND (e.origin='REVERSAL' OR e.correction_kind='REVERSAL')");
            } else {
                where.append(" AND e.origin=:origin");
                params.put("origin", filter.origin());
            }
        }
        if (filter.affectsProfit() != null) {
            where.append(" AND e.affects_profit=:affectsProfit");
            params.put("affectsProfit", filter.affectsProfit());
        }
        if (filter.dimension() != null && CashLedgerRepository.DIMENSIONS.containsKey(filter.dimension())
                && filter.groupKey() != null) {
            String col = "coalesce(cast(" + CashLedgerRepository.DIMENSIONS.get(filter.dimension()) + " AS text),'~')";
            where.append(" AND ").append(col).append("=:groupKey");
            params.put("groupKey", filter.groupKey());
        }

        String classification = "";
        if (financial != null && financial.active()) {
            classification = """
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
            where.append(" AND e.kind=:financialKind");
            params.put("financialKind", financial.financialImpact().factKind());
            if (financial.financialCategoryCode() != null) {
                where.append(" AND e.category_code=:financialCategory");
                params.put("financialCategory", financial.financialCategoryCode());
            }
            if (financial.uncategorized()) {
                where.append(" AND e.category_name IS NULL");
            }
        }

        Query query = entities.createNativeQuery(BASE_CTE + classification + select + where + tail);
        params.forEach(query::setParameter);
        return query;
    }

    private Map<UUID, Long> fetchAttachmentCounts(UUID hostId, List<UUID> entryIds) {
        if (entryIds.isEmpty()) return Map.of();
        Map<UUID, Long> map = new HashMap<>();
        for (Object[] row : attachmentRepo.countByEntryIds(hostId, entryIds)) {
            map.put(toUuid(row[0]), ((Number) row[1]).longValue());
        }
        return map;
    }

    private Map<UUID, List<UUID>> fetchAdjustmentsMap(UUID hostId, List<UUID> entryIds) {
        if (entryIds.isEmpty()) return Map.of();
        List<?> rows = entities.createNativeQuery("""
                SELECT c.adjusts_id, c.id
                FROM cash_entries c
                WHERE c.host_id = :host AND c.adjusts_id IN (:entryIds)
                ORDER BY c.recorded_at, c.id
                """)
                .setParameter("host", hostId)
                .setParameter("entryIds", entryIds)
                .getResultList();
        Map<UUID, List<UUID>> map = new HashMap<>();
        for (Object rowObj : rows) {
            Object[] row = (Object[]) rowObj;
            UUID adjustsId = toUuid(row[0]);
            UUID adjId = toUuid(row[1]);
            if (adjustsId != null && adjId != null) {
                map.computeIfAbsent(adjustsId, k -> new ArrayList<>()).add(adjId);
            }
        }
        return map;
    }

    private void recordSecurityViolation(SessionIdentity identity, String resourceType, UUID resourceId, String detail) {
        log.warn("UC56 security violation: actor={} role={} host={} resourceType={} resourceId={} detail={}",
                identity.principal().accountId(), identity.principal().role(),
                identity.principal().hostId(), resourceType, resourceId, detail);
        var tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.executeWithoutResult(status -> auditLogRepo.save(SecurityAuditLog.create(
                identity.principal().accountId(),
                identity.principal().role().name(),
                identity.principal().hostId(),
                identity.principal().customerId(),
                resourceType,
                resourceId,
                "CASH_LEDGER_FORBIDDEN_ACCESS",
                detail,
                clock.instant()
        )));
    }

    private String lookupSingleString(String sql, String paramName, Object paramValue) {
        if (paramValue == null) return null;
        List<?> rows = entities.createNativeQuery(sql).setParameter(paramName, paramValue).getResultList();
        return rows.isEmpty() ? null : (String) rows.getFirst();
    }

    private Object[] lookupSingleRow(String sql, UUID id, UUID hostId) {
        List<?> rows = entities.createNativeQuery(sql).setParameter("id", id).setParameter("host", hostId).getResultList();
        return rows.isEmpty() ? null : (Object[]) rows.getFirst();
    }

    private Object[] lookupInvoiceByPayment(UUID paymentId, UUID hostId) {
        List<?> rows = entities.createNativeQuery("""
                SELECT i.id, i.number
                FROM payments p
                JOIN invoices i ON i.id = p.invoice_id
                WHERE p.id = :paymentId AND p.host_id = :host
                """)
                .setParameter("paymentId", paymentId)
                .setParameter("host", hostId)
                .getResultList();
        return rows.isEmpty() ? null : (Object[]) rows.getFirst();
    }

    private static String voucherCode(UUID id, String origin) {
        String prefix = switch (origin == null ? "" : origin) {
            case "INVOICE_PAYMENT" -> "PT-HD";
            case "DEPOSIT_RECEIPT" -> "PT-COC";
            case "DEPOSIT_REFUND" -> "PC-COC";
            case "INTERNAL_TRANSFER" -> "CK-NB";
            case "REVERSAL" -> "DC-SO";
            default -> "TC";
        };
        return prefix + "-" + id.toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private static String scopeLabel(UUID areaId, String areaName, UUID buildingId, String buildingName,
                                     UUID roomId, String roomCode) {
        if (roomId != null) {
            return roomCode != null ? "Phòng " + roomCode : "Phòng cụ thể";
        }
        if (buildingId != null) {
            return buildingName != null ? "Tòa nhà " + buildingName : "Cấp tòa nhà";
        }
        if (areaId != null) {
            return areaName != null ? "Khu vực " + areaName : "Cấp khu vực";
        }
        return "Chi phí chung";
    }

    private static FundingFailure forbidden() {
        return new FundingFailure(HttpStatus.FORBIDDEN, "FORBIDDEN", FORBIDDEN_MESSAGE);
    }

    private static BigDecimal decimal(Object result) {
        return result == null ? BigDecimal.ZERO : new BigDecimal(result.toString());
    }

    private static UUID toUuid(Object value) {
        return switch (value) {
            case null -> null;
            case UUID u -> u;
            case byte[] bytes -> {
                var bb = java.nio.ByteBuffer.wrap(bytes);
                yield new UUID(bb.getLong(), bb.getLong());
            }
            case String s -> UUID.fromString(s);
            default -> throw new IllegalStateException("Unexpected UUID type: " + value.getClass());
        };
    }

    private static Instant instant(Object result) {
        return switch (result) {
            case null -> null;
            case Instant value -> value;
            case OffsetDateTime value -> value.toInstant();
            case java.sql.Timestamp value -> value.toInstant();
            default -> throw new IllegalStateException("Unexpected timestamp: " + result.getClass());
        };
    }
}
