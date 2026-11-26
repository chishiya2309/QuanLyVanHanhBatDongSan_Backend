package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ServiceMethodUsageService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterDtos.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterRepository.*;

@Service @RequiredArgsConstructor
public class MeterTransactions {
    private final MeterRepository repo;
    private final MeterQueries queries;
    private final MeterAccess access;
    private final HostRepository hosts;
    private final CatalogServiceRepository catalog;
    private final RoomRepository rooms;
    private final JdbcTemplate jdbc;
    private final PeriodWriteGuard guard;
    private final ServiceMethodUsageService usage;
    private final Clock clock;

    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,rollbackFor=Exception.class)
    public Item create(MeterRequests.Create command) {
        var actor=access.require(); validate(command);
        var initial=find(repo.states(actor.hostId()),command.periodId(),command.roomServiceId());
        lock(actor,initial);
        var all=repo.states(actor.hostId()); var s=find(all,command.periodId(),command.roomServiceId());
        var shown=queries.item(s,all);
        writable(s);
        if(s.readingId()!=null) throw MeterFailure.conflict("DUPLICATE_READING","Cặp kỳ–dịch vụ đã có chỉ số. Hãy chọn cập nhật");
        if(!shown.version().equals(command.version())) throw stale();
        var baseline=queries.baseline(s,all);
        if(baseline.blocked()!=null) throw MeterFailure.conflict(baseline.blocked(),"Thiếu hoặc không xác định được nguồn chỉ số đầu");
        BigDecimal start=baseline.value();
        if(baseline.initialAllowed()) {
            if(command.startIndex()==null) throw MeterFailure.conflict("MISSING_BASELINE","Cần xác nhận chỉ số đầu ban đầu");
            start=command.startIndex();
        } else if(command.startIndex()!=null) throw MeterFailure.invalid("startIndex");
        indices(start,command.endIndex());
        var config=jdbc.queryForMap("select service_id from room_service_configs where id=?",s.roomServiceId());
        usage.markUsed((UUID)config.get("service_id"));
        repo.insert(s,start,command.endIndex(),baseline.source(),"PREVIOUS_READING".equals(baseline.source())?baseline.sourceId():null,
                "HANDOVER".equals(baseline.source())?baseline.sourceId():null,actor.accountId(),clock.instant());
        all=repo.states(actor.hostId());
        return queries.item(find(all,command.periodId(),command.roomServiceId()),all);
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,rollbackFor=Exception.class)
    public Item correct(UUID id,MeterRequests.Correct command) {
        var actor=access.require();
        if(id==null || command==null || command.endIndex()==null || command.endIndex().signum()<0 || command.version()==null || !command.version().matches("[a-f0-9]{64}")) throw MeterFailure.invalid("endIndex/version");
        var initial=repo.states(actor.hostId()).stream().filter(s->id.equals(s.readingId())).findFirst().orElseThrow(MeterFailure::missing);
        lock(actor,initial);
        var all=repo.states(actor.hostId());
        var s=all.stream().filter(x->id.equals(x.readingId())).findFirst().orElseThrow(MeterFailure::missing);
        writable(s);
        var shown=queries.item(s,all);
        if(!shown.version().equals(command.version())) throw stale();
        if (s.segmentEnd() != null)
            throw MeterFailure.conflict("SEGMENTED_READING", "Hãy cập nhật các đoạn đo đã xác nhận.");
        var baseline=queries.baseline(s,all);
        if(baseline.blocked()!=null || baseline.value()==null || baseline.value().compareTo(s.start())!=0
                || !Objects.equals(baseline.source(),s.source()) || !Objects.equals(baseline.sourceId(),
                    "PREVIOUS_READING".equals(s.source())?s.sourceReadingId():"HANDOVER".equals(s.source())?s.sourceSnapshotId():null))
            throw MeterFailure.conflict("SOURCE_CHANGED","Nguồn chỉ số đã thay đổi. Vui lòng kiểm tra lại");
        indices(s.start(),command.endIndex());
        if(command.endIndex().compareTo(s.end())==0) return shown;
        // A root correction changes the inherited start of its immediate recorded children only.
        // Their end readings never change, so grandchildren retain the same inherited values.
        var dependents=all.stream().filter(x->Objects.equals(x.previousId(),s.id())).toList();
        for(var dependent:dependents) writable(dependent);
        var children=dependents.stream().filter(x->x.readingId()!=null).toList();
        for(var child:children) {
            writable(child);
            if(!"PREVIOUS_READING".equals(child.source()) || !id.equals(child.sourceReadingId())
                    || child.segmentEnd()!=null || child.start().compareTo(s.end())!=0 || child.end().compareTo(command.endIndex())<0)
                throw MeterFailure.conflict("CONTINUITY_CONFLICT","Không thể sửa vì làm mất tính liên tục ở kỳ phụ thuộc");
        }
        repo.correct(s,s.start(),command.endIndex(),actor.accountId(),clock.instant());
        for(var child:children) repo.correct(child,command.endIndex(),child.end(),actor.accountId(),clock.instant());
        all=repo.states(actor.hostId());
        return queries.item(find(all,s.period().id(),s.roomServiceId()),all);
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW, isolation=Isolation.READ_COMMITTED, rollbackFor=Exception.class)
    public Item confirmSegments(UUID periodId, UUID roomServiceId, MeterRequests.ConfirmSegments command) {
        var actor = access.require();
        var initial = find(repo.states(actor.hostId()), periodId, roomServiceId);
        lock(actor, initial);
        var all = repo.states(actor.hostId());
        var state = find(all, periodId, roomServiceId);
        writable(state);
        if (!queries.item(state, all).version().equals(command.version())) throw stale();
        var segments = validateSegments(state.period(), command.segments());
        var first = segments.getFirst();
        var baseline = queries.baseline(state, all);
        if (baseline.blocked() != null || !baseline.initialAllowed() && (baseline.value() == null
            || baseline.value().compareTo(first.startIndex()) != 0))
            throw MeterFailure.conflict("SOURCE_CHANGED", "Đoạn đầu phải khớp chỉ số đầu đã xác nhận.");
        var last = segments.getLast();
        for (var child : all) {
            if (state.id().equals(child.previousId()) && child.readingId() != null
                && child.start().compareTo(last.endIndex()) != 0) {
                throw MeterFailure.conflict("CONTINUITY_CONFLICT", "Chỉ số cuối không khớp chỉ số đầu đã lưu của kỳ tiếp theo.");
            }
        }
        var now = clock.instant();
        if (state.readingId() == null) {
            UUID catalogId = jdbc.queryForObject("select service_id from room_service_configs where id=?", UUID.class, roomServiceId);
            usage.markUsed(catalogId);
            repo.insert(state, first.startIndex(), first.endIndex(), baseline.source(),
                "PREVIOUS_READING".equals(baseline.source()) ? baseline.sourceId() : null,
                "HANDOVER".equals(baseline.source()) ? baseline.sourceId() : null, actor.accountId(), now);
            state = find(repo.states(actor.hostId()), periodId, roomServiceId);
        } else {
            repo.correct(state, first.startIndex(), first.endIndex(), actor.accountId(), now);
        }
        repo.replaceSegments(state.readingId(), segments, actor.accountId(), now);
        all = repo.states(actor.hostId());
        return queries.item(find(all, periodId, roomServiceId), all);
    }

    private List<MeterRequests.Segment> validateSegments(Period period, List<MeterRequests.Segment> input) {
        var segments = input.stream().sorted(Comparator.comparing(MeterRequests.Segment::fromAt)).toList();
        Instant next = period.fromDate().atStartOfDay(ProvisionalAccess.ZONE).toInstant();
        Instant periodEnd = period.toDate().atStartOfDay(ProvisionalAccess.ZONE).toInstant();
        for (int index = 0; index < segments.size(); index++) {
            var segment = segments.get(index);
            indices(segment.startIndex(), segment.endIndex());
            boolean initial = segment.event() == MeterRequests.SegmentEvent.INITIAL;
            if (!next.equals(segment.fromAt()) || !segment.toAt().isAfter(segment.fromAt())
                || segment.toAt().isAfter(periodEnd) || segment.toAt().getNano() % 1_000 != 0
                || (index == 0) != initial
                || !initial && (segment.reason() == null || segment.reason().isBlank()))
                throw MeterFailure.invalid("segments");
            next = segment.toAt();
        }
        if (!periodEnd.equals(next)) throw MeterFailure.invalid("segments");
        return segments;
    }

    private void lock(MeterAccess.Actor actor,State s) {
        hosts.findByIdForUpdate(actor.hostId()).orElseThrow(MeterFailure::missing);
        UUID service=jdbc.queryForObject("select service_id from room_service_configs where id=?",UUID.class,s.roomServiceId());
        catalog.lockByIdAndHostId(service,actor.hostId()).orElseThrow(MeterFailure::missing);
        rooms.findByIdAndHostIdForUpdate(s.period().roomId(),actor.hostId()).orElseThrow(MeterFailure::missing);
        var chain=repo.states(actor.hostId()).stream().filter(x->x.period().tenancyId().equals(s.period().tenancyId())&&x.roomServiceId().equals(s.roomServiceId())).map(x->x.period().id()).toList();
        guard.lock(chain);
        access.require();
    }
    private static void validate(MeterRequests.Create c) {
        if(c==null || c.periodId()==null || c.roomServiceId()==null || c.endIndex()==null || c.version()==null || !c.version().matches("[a-f0-9]{64}")) throw MeterFailure.invalid("item");
        if(c.endIndex().signum()<0 || c.startIndex()!=null&&c.startIndex().signum()<0) throw MeterFailure.invalid("endIndex/startIndex");
    }
    private static void indices(BigDecimal start,BigDecimal end) {
        if(start==null || start.signum()<0 || end==null || end.signum()<0 || end.compareTo(start)<0) throw MeterFailure.invalid("endIndex");
    }
    static State find(List<State> all,UUID period,UUID service) {
        return all.stream().filter(s->s.period().id().equals(period)&&s.roomServiceId().equals(service)).findFirst().orElseThrow(MeterFailure::missing);
    }
    private static void writable(State s) {
        if(!"OPEN".equals(s.period().status())) throw MeterFailure.conflict("PERIOD_LOCKED","Kỳ đã khóa, chỉ được xem");
        if("ISSUED".equals(s.invoiceLifecycle())) throw MeterFailure.conflict("INVOICE_ISSUED","Hóa đơn đã phát hành, chỉ được xem");
    }
    private static MeterFailure stale() { return MeterFailure.conflict("STALE_DATA","Dữ liệu đã thay đổi. Vui lòng tải lại trước khi lưu"); }
}
