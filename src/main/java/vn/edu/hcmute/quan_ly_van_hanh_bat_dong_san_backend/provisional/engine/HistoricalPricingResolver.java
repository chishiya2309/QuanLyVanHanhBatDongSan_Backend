package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.engine;

import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model.ResolvedRate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalSnapshot.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Component
public class HistoricalPricingResolver {
    public record Resolution(boolean applicable, Instant basisInstant, ResolvedRate rate) {}
    public record RecurringResolution(Resolution pricing, long billableDays) {}

    public Resolution resolve(Service service, Period period, List<Revision> revisions) {
        return resolveAt(service, period, revisions, anchor(service, period));
    }

    public RecurringResolution resolveRecurring(Service service, Period period, List<Revision> revisions) {
        Instant basis = anchor(service, period);
        var roomHistory = revisions.stream().filter(revision -> service.id().equals(revision.roomServiceConfigId())).toList();
        var atAnchor = effective(roomHistory, basis);
        if (atAnchor != null && !atAnchor.enabled()) {
            Instant afterAnchor = basis;
            basis = roomHistory.stream().filter(revision -> revision.enabled() && revision.effectiveFrom().isAfter(afterAnchor))
                .map(Revision::effectiveFrom).min(Comparator.naturalOrder()).orElse(null);
            if (basis == null) return new RecurringResolution(new Resolution(false, afterAnchor, null), 0);
        }
        var resolution = resolveAt(service, period, revisions, basis);
        if (!resolution.applicable()) return new RecurringResolution(resolution, 0);
        var from = later(period.fromDate(), date(basis));
        var to = period.toDate();
        long days = ChronoUnit.DAYS.between(from, to);
        for (var revision : roomHistory) {
            if (revision.enabled()) continue;
            var disabledFrom = later(from, date(revision.effectiveFrom()));
            var disabledTo = revision.effectiveTo() == null ? to : earlier(to, date(revision.effectiveTo()));
            if (disabledFrom.isBefore(disabledTo)) days -= ChronoUnit.DAYS.between(disabledFrom, disabledTo);
        }
        return new RecurringResolution(resolution, days);
    }

    private Instant anchor(Service service, Period period) {
        if (service.appliedAt() == null || service.method() == null) throw ProvisionalChargeException.invalidSource();
        Instant start = period.cycleStart().atStartOfDay(ProvisionalAccess.ZONE).toInstant();
        return service.appliedAt().isAfter(start) ? service.appliedAt() : start;
    }

    private LocalDate date(Instant moment) { return moment.atZone(ProvisionalAccess.ZONE).toLocalDate(); }
    private LocalDate later(LocalDate a, LocalDate b) { return a.isAfter(b) ? a : b; }
    private LocalDate earlier(LocalDate a, LocalDate b) { return a.isBefore(b) ? a : b; }

    private Resolution resolveAt(Service service, Period period, List<Revision> revisions, Instant basis) {
        if(!basis.isBefore(period.toDate().atStartOfDay(ProvisionalAccess.ZONE).toInstant()))
            return new Resolution(false,basis,null);
        var room=effective(revisions.stream().filter(r->service.id().equals(r.roomServiceConfigId())).toList(),basis);
        if(room!=null && !room.enabled()) return new Resolution(false,basis,null);
        var building=service.buildingServiceConfigId()==null?null:effective(revisions.stream()
                .filter(r->service.buildingServiceConfigId().equals(r.buildingServiceConfigId())).toList(),basis);
        var catalog=effective(revisions.stream().filter(r->service.serviceId().equals(r.serviceId())).toList(),basis);
        Long price=null; Boolean prorate=null; String source=null;
        var ids=new ArrayList<UUID>();
        Revision[] candidates={room,building,catalog}; String[] names={"ROOM","BUILDING","CATALOG"};
        for(int i=0;i<candidates.length;i++) {
            var r=candidates[i]; if(r==null || !r.enabled()) continue;
            ids.add(r.id());
            if(price==null && r.unitPrice()!=null) {
                try { price=r.unitPrice().longValueExact(); }
                catch(ArithmeticException e) { throw ProvisionalChargeException.invalidSource(); }
                source=names[i];
            }
            if(prorate==null && r.prorate()!=null) prorate=r.prorate();
        }
        return new Resolution(true,basis,new ResolvedRate(price,service.method(),prorate,
                basis.atZone(ProvisionalAccess.ZONE).toLocalDate(),ids,source));
    }
    private Revision effective(List<Revision> history, Instant basis) {
        var sorted=history.stream().sorted(Comparator.comparing(Revision::effectiveFrom,
                Comparator.nullsFirst(Comparator.naturalOrder()))).toList();
        Revision previous=null,found=null;
        for(var r:sorted) {
            int owners=(r.serviceId()!=null?1:0)+(r.roomServiceConfigId()!=null?1:0)+(r.buildingServiceConfigId()!=null?1:0);
            if(r.id()==null || owners!=1 || r.effectiveFrom()==null
                    || r.serviceId()!=null && (r.unitPrice()==null || r.prorate()==null)
                    || r.effectiveTo()!=null && !r.effectiveFrom().isBefore(r.effectiveTo())
                    || r.unitPrice()!=null && (r.unitPrice().signum()<0 || r.unitPrice().stripTrailingZeros().scale()>0))
                throw ProvisionalChargeException.invalidSource();
            if(previous!=null && (previous.effectiveTo()==null || previous.effectiveTo().isAfter(r.effectiveFrom())))
                throw ProvisionalChargeException.invalidSource();
            previous=r;
            if(!basis.isBefore(r.effectiveFrom()) && (r.effectiveTo()==null || basis.isBefore(r.effectiveTo()))) found=r;
        }
        return found;
    }
}
