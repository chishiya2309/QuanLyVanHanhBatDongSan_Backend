package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterDtos.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterDtos.Period;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterRepository.*;

@Service @RequiredArgsConstructor
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class MeterQueries {
    private final MeterRepository repo;
    private final MeterAccess access;
    public Page<Period> periods(LocalDate from,LocalDate to,UUID building,List<UUID> rooms,int page,int size) {
        var actor=access.require();
        if(from==null || to==null || !from.isBefore(to)) throw MeterFailure.invalid("fromDate/toDate");
        repo.checkFilters(actor.hostId(),building,rooms);
        return page(repo.periods(actor.hostId()).stream().filter(p->p.fromDate().isBefore(to)&&p.toDate().isAfter(from))
                .filter(p->matches(p,building,rooms)).toList(),page,size);
    }
    public Page<Item> items(Scope scope,int page,int size) {
        var actor=access.require(); var all=repo.states(actor.hostId()); var selected=select(actor.hostId(),scope,all);
        return page(selected.stream().map(s->item(s,all)).toList(),page,size);
    }
    public Item get(UUID id) {
        var actor=access.require(); var all=repo.states(actor.hostId());
        return item(all.stream().filter(s->id.equals(s.readingId())).findFirst().orElseThrow(MeterFailure::missing),all);
    }
    public List<MeterRepository.ConfirmedSegment> segments(UUID periodId, UUID roomServiceId) {
        var actor = access.require();
        var all = repo.states(actor.hostId());
        var state = MeterTransactions.find(all, periodId, roomServiceId);
        return state.readingId() == null ? List.of() : repo.segments(state.readingId());
    }

    public Progress progress(Scope scope) {
        var actor=access.require(); var all=repo.states(actor.hostId()); var selected=select(actor.hostId(),scope,all);
        Map<UUID,List<State>> grouped=new LinkedHashMap<>();
        selected.forEach(s->grouped.computeIfAbsent(s.period().roomId(),k->new ArrayList<>()).add(s));
        var pending=new ArrayList<PendingRoom>();
        grouped.forEach((room,states)->{
            var missing=states.stream().filter(s->!validSaved(s,all,new HashSet<>())).map(State::id).toList();
            if(!missing.isEmpty()) { var p=states.getFirst().period(); pending.add(new PendingRoom(room,p.roomCode(),p.buildingId(),missing)); }
        });
        return new Progress(grouped.size(),grouped.size()-pending.size(),pending.size(),pending.stream().map(PendingRoom::roomId).toList(),pending);
    }
    private List<State> select(UUID host,Scope scope,List<State> all) {
        if(scope==null || scope.periodIds()==null || scope.periodIds().isEmpty() || scope.periodIds().stream().anyMatch(Objects::isNull)) throw MeterFailure.invalid("periodIds");
        repo.checkFilters(host,scope.buildingId(),scope.roomIds());
        var ids=new HashSet<>(scope.periodIds());
        var own=repo.periods(host).stream().map(Period::id).collect(java.util.stream.Collectors.toSet());
        if(!own.containsAll(ids)) throw MeterFailure.missing();
        return all.stream().filter(s->ids.contains(s.period().id())&&matches(s.period(),scope.buildingId(),scope.roomIds())).toList();
    }
    private static boolean matches(Period p,UUID building,List<UUID> rooms) {
        return (building==null||building.equals(p.buildingId()))&&(rooms==null||rooms.contains(p.roomId()));
    }
    public record Baseline(BigDecimal value,String source,UUID sourceId,boolean initialAllowed,String blocked,Object evidence) {}
    public Baseline baseline(State s,List<State> all) {
        if(s.previousId()!=null) {
            var prev=all.stream().filter(p->p.id().equals(s.previousId())).findFirst().orElse(null);
            if(prev==null || !prev.period().tenancyId().equals(s.period().tenancyId()) || !prev.roomServiceId().equals(s.roomServiceId())
                    || prev.period().toDate().isAfter(s.period().fromDate()) || !validSaved(prev,all,new HashSet<>()))
                return new Baseline(null,null,null,false,"PREVIOUS_READING_MISSING",s.previousId());
            return new Baseline(prev.effectiveEnd(),"PREVIOUS_READING",prev.readingId(),false,null,
                List.of(prev.id(),prev.readingId(),prev.readingVersion(),prev.effectiveEnd()));
        }
        if(!s.initial()) return new Baseline(null,null,null,false,"MISSING_BASELINE",null);
        // A later handover confirmation must not replace a baseline already confirmed and saved by Host.
        if(s.readingId()!=null && "HOST_CONFIRMED".equals(s.source()))
            return new Baseline(s.start(),"HOST_CONFIRMED",null,false,null,s.start());
        var snapshots=repo.snapshots(s);
        if(snapshots.size()>1) return new Baseline(null,null,null,false,"AMBIGUOUS_BASELINE",snapshots);
        if(!snapshots.isEmpty()) {
            var snap=snapshots.getFirst();
            if(!validSnapshot(s,snap))
                return new Baseline(null,null,null,false,"INVALID_BASELINE",snap);
            return new Baseline(snap.value(),"HANDOVER",snap.id(),false,null,snap);
        }
        return new Baseline(null,"HOST_CONFIRMED",null,true,null,"INITIAL_CONFIRMATION");
    }
    public boolean validSaved(State s,List<State> all,Set<UUID> visited) {
        if(!visited.add(s.id()) || s.readingId()==null || s.start()==null || s.end()==null || s.start().signum()<0 || s.end().compareTo(s.start())<0) return false;
        if("PREVIOUS_READING".equals(s.source())) {
            var p=all.stream().filter(x->Objects.equals(x.id(),s.previousId())).findFirst().orElse(null);
            return p!=null && p.period().tenancyId().equals(s.period().tenancyId()) && p.roomServiceId().equals(s.roomServiceId())
                    && !p.period().toDate().isAfter(s.period().fromDate()) && Objects.equals(p.readingId(),s.sourceReadingId())
                    && validSaved(p,all,visited) && s.start().compareTo(p.effectiveEnd())==0;
        }
        if(!s.initial()) return false;
        if("HOST_CONFIRMED".equals(s.source())) return true;
        return "HANDOVER".equals(s.source()) && repo.snapshots(s).stream().anyMatch(x->validSnapshot(s,x)&&x.id().equals(s.sourceSnapshotId())&&x.value().compareTo(s.start())==0);
    }
    private static boolean validSnapshot(State s,Snapshot snapshot) {
        return snapshot.value().signum()>=0 && !snapshot.occurredAt().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate().isAfter(s.period().fromDate());
    }
    public Item item(State s,List<State> all) {
        var baseline=baseline(s,all); var p=s.period();
        String blocked=!"OPEN".equals(p.status())?"PERIOD_LOCKED":"ISSUED".equals(s.invoiceLifecycle())?"INVOICE_ISSUED":baseline.blocked();
        BigDecimal start=baseline.value();
        return new Item(s.id(),p.id(),s.roomServiceId(),p.roomId(),p.roomCode(),p.buildingId(),s.buildingName(),s.serviceName(),s.unit(),
            p.fromDate(),p.toDate(),p.cycleStart(),p.cycleEnd(),p.status(),s.readingId(),start,s.effectiveEnd(),
            s.segmentConsumption()!=null?s.segmentConsumption():s.readingId()!=null&&start!=null?s.end().subtract(start):null,
            baseline.source(),baseline.sourceId(),baseline.initialAllowed(),
            s.readingId()==null&&blocked==null,s.readingId()!=null&&s.segmentEnd()==null&&blocked==null,blocked,version(s,baseline,all));
    }
    private String version(State s,Baseline b,List<State> all) {
        try {
            var digest=MessageDigest.getInstance("SHA-256");
            var dependencies=all.stream().filter(x->Objects.equals(x.previousId(),s.id())).map(x->List.of(x.id(),x.periodVersion(),Objects.toString(x.invoiceLifecycle(),""),x.readingVersion(),Objects.toString(x.end(),""))).toList();
            String value=s.toString()+"|"+b+"|"+dependencies;
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static <T> Page<T> page(List<T> rows,int page,int size) {
        if(page<0||size<1||size>100) throw MeterFailure.invalid("page/size");
        int from=(int)Math.min((long)page*size,rows.size()),to=Math.min(from+size,rows.size());
        return new Page<>(List.copyOf(rows.subList(from,to)),rows.size(),page,size);
    }
}
