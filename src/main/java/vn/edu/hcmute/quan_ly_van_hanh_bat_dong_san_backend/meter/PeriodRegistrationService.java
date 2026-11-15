package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ServiceMethodUsageService;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;

/**
 * Internal producer boundary, NOT exposed by UC37 REST.
 * The billing module supplies the complete set of applicable metered services, including explicit
 * empty sets; it owns calendar generation and completeness. Backfilled method history must be proven
 * by that producer: this module never infers historical charge methods from today's configuration.
 */
@Service @RequiredArgsConstructor
public class PeriodRegistrationService {
    private final MeterAccess access;
    private final HostRepository hosts;
    private final RoomTenancyRepository tenancies;
    private final RoomServiceConfigRepository configs;
    private final CatalogServiceRepository catalog;
    private final RoomRepository rooms;
    private final PriceRevisionRepository revisions;
    private final MeterRepository repo;
    private final JdbcTemplate jdbc;
    private final ServiceMethodUsageService usage;
    private final jakarta.persistence.EntityManager entityManager;
    public record Requirement(UUID roomServiceId,UUID previousRequirementId,boolean initialPeriod) {}
    @Transactional(isolation=Isolation.READ_COMMITTED,rollbackFor=Exception.class)
    public UUID register(UUID tenancyId,LocalDate from,LocalDate to,LocalDate cycleStart,LocalDate cycleEnd,List<Requirement> requirements) {
        var actor=access.require();
        if(tenancyId==null||from==null||to==null||cycleStart==null||cycleEnd==null||requirements==null
                || !from.isBefore(to)||cycleStart.isAfter(from)||cycleEnd.isBefore(to)) throw MeterFailure.invalid("period");
        hosts.findByIdForUpdate(actor.hostId()).orElseThrow(MeterFailure::missing);
        var t=tenancies.findById(tenancyId).orElseThrow(MeterFailure::missing);
        if(!t.getRentalContract().getHost().getId().equals(actor.hostId())) throw MeterFailure.missing();
        if(from.isBefore(t.getFromDate())||t.getToDate()!=null&&to.isAfter(t.getToDate())) throw MeterFailure.invalid("period");
        if(requirements.stream().anyMatch(r->r==null||r.roomServiceId()==null) || requirements.stream().map(Requirement::roomServiceId).distinct().count()!=requirements.size()) throw MeterFailure.invalid("requirements");
        var selected=requirements.stream().map(r->configs.findScoped(r.roomServiceId(),actor.hostId()).orElseThrow(MeterFailure::missing)).toList();
        selected.stream().map(c->c.getCatalogService().getId()).distinct().sorted().forEach(id->{
            var locked=catalog.lockByIdAndHostId(id,actor.hostId()).orElseThrow(MeterFailure::missing);
            entityManager.refresh(locked);
        });
        rooms.findByIdAndHostIdForUpdate(t.getRoom().getId(),actor.hostId()).orElseThrow(MeterFailure::missing);
        if(jdbc.queryForObject("select count(*) from billing_periods where tenancy_id=? and from_date<? and to_date>?",Long.class,tenancyId,to,from)>0)
            throw MeterFailure.conflict("PERIOD_OVERLAP","Phần kỳ bị chồng");
        UUID period=UUID.randomUUID();
        jdbc.update("insert into billing_periods(id,tenancy_id,from_date,to_date,cycle_start,cycle_end,status,version) values(?,?,?,?,?,?,'OPEN',0)",
                period,tenancyId,from,to,cycleStart,cycleEnd);
        for(int i=0;i<requirements.size();i++) {
            var input=requirements.get(i); var c=selected.get(i); var s=c.getCatalogService();
            if(!c.getRoom().getId().equals(t.getRoom().getId()) || s.getMethod()!=ChargeMethod.METERED) throw MeterFailure.invalid("roomServiceId");
            Instant basis=cycleStart.atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
            if(c.getAppliedAt().isAfter(basis)) basis=c.getAppliedAt();
            if(!basis.isBefore(to.atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant())) throw MeterFailure.invalid("basisAt");
            final var effective=basis;
            var history=revisions.historyForRooms(actor.hostId(),List.of(c.getId()));
            var matching=history.stream().filter(p->p.effectiveAt(effective)).toList();
            if(matching.size()!=1||!matching.getFirst().isEnabled()) throw MeterFailure.conflict("MISSING_APPLICATION_HISTORY","Không đủ bằng chứng áp dụng dịch vụ tại kỳ");
            var earlier=repo.states(actor.hostId()).stream().filter(x->x.period().tenancyId().equals(tenancyId)&&x.roomServiceId().equals(c.getId()))
                    .sorted(Comparator.comparing(x->x.period().fromDate())).toList();
            if(earlier.stream().anyMatch(x->!x.period().toDate().isBefore(to))) throw MeterFailure.conflict("CHAIN_ORDER","Phải tiếp nhận kỳ theo thứ tự thời gian, không chèn vào chuỗi đã có");
            if(input.initialPeriod()) {
                LocalDate start=c.getAppliedAt().atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate();
                if(start.isBefore(t.getFromDate())) start=t.getFromDate();
                if(!earlier.isEmpty()||input.previousRequirementId()!=null||start.isBefore(from)||!start.isBefore(to))
                    throw MeterFailure.conflict("INVALID_CHAIN_START","Không được coi khoảng trống trong chuỗi là lần ghi đầu");
            } else if(earlier.isEmpty()||!Objects.equals(earlier.getLast().id(),input.previousRequirementId()))
                throw MeterFailure.conflict("PREVIOUS_REQUIREMENT_MISSING","Thiếu nghĩa vụ kỳ trước trong đúng chuỗi đo");
            jdbc.update("""
                insert into period_meter_requirements(id,period_id,room_service_id,previous_requirement_id,initial_period,basis_at,
                room_revision_id,service_name,unit,method,version) values(?,?,?,?,?,?,?,?,?,'METERED',0)
                """,UUID.randomUUID(),period,c.getId(),input.previousRequirementId(),input.initialPeriod(),Timestamp.from(basis),matching.getFirst().getId(),s.getName(),s.getUnit());
            // Persisted period usage evidence must prevent a later change to the charge method.
            usage.markUsed(s.getId());
        }
        return period;
    }
}
