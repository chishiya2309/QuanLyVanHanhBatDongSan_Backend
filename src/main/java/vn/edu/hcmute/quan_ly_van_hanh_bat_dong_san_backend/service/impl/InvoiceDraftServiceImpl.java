package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalChargeRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalChargeRepository.Source;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService;

import java.sql.Date;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceDraftServiceImpl implements InvoiceDraftService {
    private final InvoiceStore store;
    private final ProvisionalAccess access;
    private final ProvisionalChargeRepository sources;
    private final InvoiceDraftCalculator calculator;
    private final ObjectMapper json;
    private final PlatformTransactionManager transactions;

    @Override
    @Transactional
    public void setRentWaiver(UUID period, boolean active, String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 500)
            throw bad("Hãy nhập lý do điều chỉnh miễn tiền thuê.");
        var actor = host();
        var locked = store.lockPeriod(period, actor.hostId());
        if (locked == null)
            throw ProvisionalChargeException.missing();
        requireOpen(locked);
        UUID invoice = store.findByPeriod(period);
        Calculation previous = null;
        if (invoice != null) {
            var row = store.draftState(invoice);
            if (!"DRAFT".equals(row.get("lifecycle")))
                throw conflict("Hóa đơn đã phát hành.");
            var text = (String) row.get("calculation");
            if (text != null)
                previous = readCalculation(text);
        }
        var data = source(period, actor).snapshot();
        if (active
                && (data.adjustments().stream().anyMatch(adjustment -> Boolean.TRUE.equals(adjustment.rentDiscount()))
                        || manual(previous).stream().anyMatch(line -> line.kind() == Kind.RENT_DISCOUNT)))
            throw conflict("Kỳ đã có khoản giảm trừ tiền thuê.");
        boolean alreadyActive = data.rentWaiver() != null && data.rentWaiver().active();
        if (alreadyActive != active)
            store.recordRentWaiver(period, active, reason.strip(), actor.accountId());
    }

    @Override
    @Transactional
    public void configurePaymentTerm(UUID contract, Integer days) {
        if (days != null && (days < 0))
            throw bad("Thời hạn thanh toán không hợp lệ.");
        if (!store.updatePaymentTerm(contract, host().hostId(), days))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hợp đồng.");
    }

    @Override
    @Transactional
    public BatchItem create(UUID period, LocalDate dueDate, boolean confirmPastDue) {
        return createForHost(host(), period, dueDate, confirmPastDue);
    }

    @Override
    @Transactional
    public BatchItem createForSystem(UUID hostId, UUID hostAccountId, UUID period) {
        return createForHost(new Actor(hostAccountId, hostId, null, AccountRole.HOST), period, null, false);
    }

    private BatchItem createForHost(Actor actor, UUID period, LocalDate dueDate, boolean confirmPastDue) {
        var locked = store.lockPeriod(period, actor.hostId());
        if (locked == null)
            throw ProvisionalChargeException.missing();
        UUID existing = store.findByPeriod(period);
        if (existing != null)
            return new BatchItem(period, existing, "EXISTS", "Kỳ đã có hóa đơn.");
        requireOpen(locked);
        var details = store.draftDefaults(period, actor.hostId());
        if (details == null)
            throw ProvisionalChargeException.invalidContext();
        LocalDate due = dueDate != null ? dueDate : suggestedDue(details);
        boolean acknowledged = validateDue(due, confirmPastDue);
        var calculated = calculate(period, actor, List.of());
        UUID id = UUID.randomUUID();
        store.createDraft(id, period, "HD" + id.toString().replace("-", "").toUpperCase(Locale.ROOT));
        var state = new Draft(id, period, actor, (UUID) locked.get("room_id"), store.draftState(id), null);
        var review = save(state, calculated, due, acknowledged, "CREATE", null);
        return new BatchItem(period, id, review.canIssue() ? "READY" : "NEEDS_ATTENTION", review.message());
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Review review(UUID invoice) {
        var state = load(invoice, false);
        var calculation = state.calculation();
        var changed = new ArrayList<String>();
        boolean stale = false;
        if (calculation != null) {
            var latest = source(state.period(), state.actor());
            stale = !calculation.sourceFingerprint().equals(InvoiceDraftCalculator.fingerprint(latest));
            if (stale)
                latest.billingVersions().forEach((key, version) -> {
                    if (!version.equals(calculation.sourceVersions().get(key)))
                        changed.add(key);
                });
        }
        return review(state, state.version(), calculation, state.due(), state.pastDueConfirmed(), stale, changed);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Preview preview(UUID invoice) {
        var state = load(invoice, false);
        var previous = state.calculation();
        var next = calculator.calculate(source(state.period(), state.actor()), manual(previous));
        var before = indexed(previous);
        var after = indexed(next);
        var keys = new TreeSet<>(before.keySet());
        keys.addAll(after.keySet());
        var changes = keys.stream().filter(key -> !sameLine(before.get(key), after.get(key)))
                .map(key -> new Change(key, before.get(key), after.get(key))).toList();
        Long delta = null;
        if (previous != null && previous.total() != null && next.total() != null)
            delta = next.total() - previous.total();
        return new Preview(state.version(), next, changes, delta);
    }

    @Override
    @Transactional
    public Review confirm(UUID invoice, long version, String fingerprint) {
        var state = load(invoice, true);
        checkVersion(state, version);
        var calculated = calculate(state.period(), state.actor(), manual(state.calculation()));
        if (!calculated.sourceFingerprint().equals(fingerprint))
            throw ProvisionalChargeException.stale();
        return save(state, calculated, state.due(), state.pastDueConfirmed(), "RECALCULATE", null);
    }

    @Override
    @Transactional
    public Review edit(UUID invoice, long version, LocalDate dueDate, boolean confirmPastDue,
            List<ManualLine> manualLines, List<UUID> removeManualLineIds, String reason) {
        var state = load(invoice, true);
        checkVersion(state, version);
        var old = state.calculation();
        if (old == null)
            throw conflict("Hãy tính lại hóa đơn nháp trước khi chỉnh sửa.");
        var requested = editManualLines(old.manualLines(), manualLines, removeManualLineIds, reason);
        boolean changed = !requested.equals(old.manualLines());
        if (changed && (reason == null || reason.isBlank()))
            throw bad("Hãy nhập lý do điều chỉnh dòng phí.");
        var calculated = calculate(state.period(), state.actor(), requested);
        if (!calculated.sourceFingerprint().equals(old.sourceFingerprint()))
            throw ProvisionalChargeException.stale();
        if (changed && calculated.issues().stream().anyMatch(issue -> "NEGATIVE_TOTAL".equals(issue.code())
                || "RENT_DISCOUNT_CONFLICT".equals(issue.code()) || issue.source().startsWith("manual:")))
            throw bad("Điều chỉnh thủ công không hợp lệ hoặc làm tổng hóa đơn âm.");
        LocalDate due = dueDate == null ? state.due() : dueDate;
        boolean confirmed = confirmPastDue || Objects.equals(due, state.due()) && state.pastDueConfirmed();
        boolean acknowledged = validateDue(due, confirmed);
        return save(state, calculated, due, acknowledged, "EDIT", reason);
    }

    @Override
    @Transactional
    public void delete(UUID invoice, long version) {
        var state = load(invoice, true);
        checkVersion(state, version);
        store.auditDraft(invoice, state.period(), state.actor().accountId(), "DELETE", auditState(state), null);
        store.deleteDraft(invoice);
    }

    @Override
    public Batch batch(List<UUID> periods) {
        var actor = host();
        var tx = new TransactionTemplate(transactions);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        var results = new ArrayList<BatchItem>();
        var counts = new LinkedHashMap<String, Long>();
        List.of("READY", "NEEDS_ATTENTION", "EXISTS", "FAILED").forEach(key -> counts.put(key, 0L));
        for (UUID period : periods) {
            BatchItem item;
            try {
                item = tx.execute(status -> createForHost(actor, period, null, false));
            } catch (ResponseStatusException error) {
                item = new BatchItem(period, null, "FAILED", error.getReason());
            } catch (ProvisionalChargeException error) {
                item = new BatchItem(period, null, "FAILED", error.getMessage());
            } catch (RuntimeException error) {
                log.error("Draft batch failed for period {}", period, error);
                item = new BatchItem(period, null, "FAILED", "Không thể lưu hóa đơn cho kỳ này.");
            }
            results.add(item);
            counts.merge(item.status(), 1L, Long::sum);
        }
        return new Batch(List.copyOf(results), Collections.unmodifiableMap(counts));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Preflight> preflight(List<UUID> periods) {
        var actor = host();
        var result = new ArrayList<Preflight>();
        for (UUID period : periods) {
            var details = store.draftDefaults(period, actor.hostId());
            if (details == null) {
                result.add(
                        new Preflight(period, null, null, null, List.of(), "Không tìm thấy kỳ trong phạm vi quản lý."));
                continue;
            }
            UUID invoice = (UUID) details.get("invoice_id");
            if (invoice != null || !"OPEN".equals(details.get("status"))) {
                result.add(new Preflight(period, invoice, null, null, List.of(),
                        invoice == null ? "Kỳ tính tiền đã chốt." : "Kỳ đã có hóa đơn."));
                continue;
            }
            try {
                var calculation = calculator.calculate(source(period, actor), List.of());
                LocalDate due = suggestedDue(details);
                String message = due == null ? "Chưa cấu hình thời hạn thanh toán."
                        : due.isBefore(access.today()) ? "Ngày đến hạn đề xuất đã qua." : null;
                result.add(new Preflight(period, null, due, calculation.status(), calculation.issues(), message));
            } catch (ProvisionalChargeException error) {
                result.add(new Preflight(period, null, null, null, List.of(), error.getMessage()));
            }
        }
        return List.copyOf(result);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> defaults(UUID period) {
        var details = store.draftDefaults(period, host().hostId());
        if (details == null)
            throw ProvisionalChargeException.missing();
        return scheduleDetails(details);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Map<String, Object>> schedule(UUID building, UUID room, LocalDate from, LocalDate to, String status) {
        if (from != null && to != null && from.isAfter(to))
            throw bad("Khoảng ngày lọc không hợp lệ.");
        return store.draftSchedule(host().hostId(), building, room, from, to).stream()
                .map(this::scheduleDetails)
                .filter(row -> status == null || status.equals(row.get("scheduleStatus"))
                        || status.equals(row.get("calculation_status")))
                .toList();
    }

    private Map<String, Object> scheduleDetails(Map<String, Object> row) {
        LocalDate date = scheduledDate(row);
        String lifecycle = (String) row.get("lifecycle");
        var waiver = (String) row.remove("rent_waiver");
        row.put("rentWaiver", waiver == null ? null : json.readTree(waiver));
        row.put("scheduledBillingDate", date);
        row.put("draftDate", lifecycle == null ? access.today() : null);
        row.put("requiresRecalculation", "DRAFT".equals(lifecycle) && row.get("calculation_status") == null);
        LocalDate suggested = lifecycle == null ? suggestedDue(row) : null;
        row.put("dueDate", row.get("due_date") instanceof Date due ? due.toLocalDate() : null);
        row.put("suggestedDueDate", suggested);
        row.put("suggestedDueDatePast", suggested != null && suggested.isBefore(access.today()));
        row.put("scheduleStatus", lifecycle != null ? lifecycle
                : date.isBefore(access.today()) ? "OVERDUE"
                        : date.equals(access.today()) ? "DUE" : "UPCOMING");
        return row;
    }

    private LocalDate scheduledDate(Map<String, Object> row) {
        return ((Date) row.get("to_date")).toLocalDate().minusDays(1);
    }

    private LocalDate suggestedDue(Map<String, Object> row) {
        var term = (Number) row.get("payment_term_days");
        try {
            return term == null ? null : scheduledDate(row).plusDays(term.longValue());
        } catch (DateTimeException error) {
            throw bad("Ngày đến hạn nằm ngoài khoảng hỗ trợ.");
        }
    }

    private Draft load(UUID id, boolean lock) {
        var actor = host();
        UUID period = store.scopedPeriod(id, actor.hostId());
        if (period == null)
            throw InvoiceQueryServiceImpl.inaccessible(store, id, actor);
        var data = store.period(period, actor.hostId(), lock);
        var row = store.draftState(id);
        if (data == null || row == null)
            throw InvoiceQueryServiceImpl.inaccessible(store, id, actor);
        if (!"DRAFT".equals(row.get("lifecycle")))
            throw conflict("Hóa đơn không còn ở trạng thái nháp.");
        requireOpen(data);
        var text = (String) row.get("calculation");
        return new Draft(id, period, actor, (UUID) data.get("room_id"), row,
                text == null ? null : readCalculation(text));
    }

    private Review save(Draft draft, Calculation calculation, LocalDate due, boolean acknowledged, String action,
            String reason) {
        String serialized = json.writeValueAsString(calculation);
        store.saveDraft(draft.id(), draft.actor().accountId(), due, acknowledged, serialized);
        var next = new LinkedHashMap<String, Object>();
        next.put("calculation", calculation);
        next.put("dueDate", due);
        next.put("pastDueConfirmed", acknowledged);
        next.put("reason", reason);
        store.auditDraft(draft.id(), draft.period(), draft.actor().accountId(), action,
                "CREATE".equals(action) ? null : auditState(draft), json.writeValueAsString(next));
        return review(draft, draft.version() + 1, calculation, due, acknowledged, false, List.of());
    }

    private String auditState(Draft draft) {
        var state = new LinkedHashMap<String, Object>();
        state.put("calculation", draft.calculation());
        state.put("dueDate", draft.due());
        state.put("pastDueConfirmed", draft.pastDueConfirmed());
        return json.writeValueAsString(state);
    }

    private Review review(Draft draft, long version, Calculation calculation, LocalDate due, boolean acknowledged,
            boolean stale, List<String> changedSources) {
        boolean mustCalculate = calculation == null || stale;
        boolean pastDue = due != null && due.isBefore(access.today()) && !acknowledged;
        boolean complete = !mustCalculate && calculation.status() == Status.COMPLETE;
        boolean needsPayment = complete && due != null && !pastDue
                && calculation.total() > 0 && !store.hasPaymentInstructions(draft.room(), draft.actor().hostId());
        boolean ready = complete && due != null && !pastDue && !needsPayment;
        String message = calculation == null ? "Hãy tính lại hóa đơn nháp trước khi phát hành."
                : stale ? "Dữ liệu nguồn của kỳ đã thay đổi. Hãy xem trước và tính lại."
                        : due == null ? "Hãy bổ sung ngày đến hạn."
                                : pastDue ? "Ngày đến hạn đã qua. Hãy xác nhận hoặc điều chỉnh."
                                        : !complete ? "Hãy xử lý các vấn đề tính toán trước khi phát hành."
                                                : needsPayment ? "Hãy kiểm tra cấu hình nhận thanh toán của phòng."
                                                        : null;
        return new Review(version, due, mustCalculate, stale, ready, message, List.copyOf(changedSources), calculation);
    }

    private Calculation calculate(UUID period, Actor actor, List<ManualLine> manual) {
        var source = source(period, actor);
        var result = calculator.calculate(source, manual);
        if (!result.sourceFingerprint().equals(fingerprint(period, actor)))
            throw ProvisionalChargeException.stale();
        return result;
    }

    private String fingerprint(UUID period, Actor actor) {
        return InvoiceDraftCalculator.fingerprint(source(period, actor));
    }

    private Source source(UUID period, Actor actor) {
        var source = sources.snapshot(period, actor.hostId(), null).orElseThrow(ProvisionalChargeException::missing);
        var context = source.snapshot().period();
        boolean outsideTenancyEnd = context.tenancyTo() != null
            && ("ACTIVE".equals(context.rentalStatus())
                ? context.toDate().isAfter(context.tenancyTo())
                : !context.fromDate().isBefore(context.tenancyTo()));
        if (!actor.hostId().equals(context.roomHostId()) || !actor.hostId().equals(context.customerHostId())
            || context.rentalStatus() == null || context.tenancyFrom() == null || context.fromDate().isBefore(context.tenancyFrom())
            || outsideTenancyEnd)
            throw ProvisionalChargeException.invalidContext();
        if (source.snapshot().services().stream().anyMatch(service -> !actor.hostId().equals(service.hostId())
            || !context.roomId().equals(service.roomId()))) throw ProvisionalChargeException.denied();
        return source;
    }

    private Calculation readCalculation(String snapshot) {
        return json.readerFor(Calculation.class)
                .with(tools.jackson.databind.DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).readValue(snapshot);
    }

    private boolean sameLine(Line before, Line after) {
        if (before == null || after == null)
            return before == after;
        return json.valueToTree(before).equals((left, right) -> {
            if (left.isNumber() && right.isNumber())
                return left.decimalValue().compareTo(right.decimalValue());
            return left.equals(right) ? 0 : 1;
        }, json.valueToTree(after));
    }

    private List<ManualLine> manual(Calculation calculation) {
        return calculation == null ? List.of() : calculation.manualLines();
    }

    private Map<String, Line> indexed(Calculation calculation) {
        return calculation == null ? Map.of()
                : calculation.lines().stream().collect(Collectors.toMap(Line::key, Function.identity()));
    }

    private List<ManualLine> editManualLines(List<ManualLine> previous, List<ManualLine> upserts,
            List<UUID> removals, String reason) {
        var result = new TreeMap<UUID, ManualLine>();
        previous.forEach(line -> result.put(line.id(), line));
        var removed = removals == null ? Set.<UUID>of() : new HashSet<>(removals);
        for (UUID id : removed) {
            if (result.remove(id) == null)
                throw bad("Không tìm thấy dòng thủ công cần xóa.");
        }
        if (upserts != null) {
            for (var line : validateManual(upserts, previous, reason)) {
                if (removed.contains(line.id()))
                    throw bad("Một dòng không thể vừa cập nhật vừa xóa.");
                result.put(line.id(), line);
            }
        }
        return List.copyOf(result.values());
    }

    private List<ManualLine> validateManual(List<ManualLine> lines, List<ManualLine> previous, String reason) {
        var oldReasons = previous.stream().collect(Collectors.toMap(ManualLine::id, ManualLine::reason));
        var ids = new HashSet<UUID>();
        var result = new ArrayList<ManualLine>();
        for (var line : lines) {
            UUID id = line.id() == null ? UUID.randomUUID() : line.id();
            String lineReason = line.reason() == null || line.reason().isBlank()
                    ? oldReasons.getOrDefault(id, reason)
                    : line.reason();
            boolean validPair = line.quantity() != null && line.unitPrice() != null
                    && line.quantity().signum() >= 0 && line.unitPrice().signum() >= 0;
            if (!ids.add(id) || line.name() == null || line.name().isBlank() || line.kind() == null
                    || lineReason == null || lineReason.isBlank() || lineReason.length() > 500
                    || line.name().length() > 255
                    || (line.amount() == null ? !validPair
                            : line.amount().signum() < 0 || line.quantity() != null || line.unitPrice() != null))
                throw bad("Dòng phí thủ công không hợp lệ.");
            result.add(new ManualLine(id, line.name(), line.kind(), line.quantity(), line.unitPrice(), line.amount(),
                    lineReason));
        }
        return result.stream().sorted(Comparator.comparing(ManualLine::id)).toList();
    }

    private boolean validateDue(LocalDate due, boolean confirmed) {
        if (due == null)
            return false;
        if (due.getYear() < 1 || due.getYear() > 9999)
            throw bad("Ngày đến hạn không hợp lệ.");
        return confirmed && due.isBefore(access.today());
    }

    private void checkVersion(Draft state, long version) {
        if (state.version() != version)
            throw conflict("Hóa đơn đã thay đổi. Hãy tải lại dữ liệu.");
    }

    private void requireOpen(Map<String, Object> period) {
        if (!"OPEN".equals(period.get("status")))
            throw conflict("Kỳ tính tiền đã chốt.");
    }

    private Actor host() {
        return access.require(AccountRole.HOST);
    }

    private ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private record Draft(UUID id, UUID period, Actor actor, UUID room, Map<String, Object> row,
            Calculation calculation) {
        long version() {
            return ((Number) row.get("version")).longValue();
        }

        LocalDate due() {
            return row.get("due_date") instanceof Date date ? date.toLocalDate() : null;
        }

        boolean pastDueConfirmed() {
            return Boolean.TRUE.equals(row.get("draft_past_due_confirmed"));
        }
    }
}
