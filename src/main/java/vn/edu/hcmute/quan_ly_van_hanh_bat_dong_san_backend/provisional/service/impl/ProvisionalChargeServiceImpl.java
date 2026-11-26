package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.engine.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalSnapshot.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess.Actor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.service.ProvisionalChargeService;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service @RequiredArgsConstructor
@Transactional(readOnly=true,isolation=Isolation.READ_COMMITTED)
public class ProvisionalChargeServiceImpl implements ProvisionalChargeService {
    private final ProvisionalAccess access;
    private final ProvisionalChargeRepository repository;
    private final HistoricalPricingResolver pricing;
    private final ProvisionalCalculationEngine engine;

    @Override public ProvisionalPeriodListResult getHostUnclosedPeriods() { return list(AccountRole.HOST); }
    @Override public ProvisionalPeriodListResult getCustomerUnclosedPeriods() { return list(AccountRole.CUSTOMER); }
    @Override public ProvisionalChargeDetailResponse getHostProvisionalDetail(UUID periodId) { return detail(periodId,AccountRole.HOST); }
    @Override public ProvisionalChargeDetailResponse getCustomerProvisionalDetail(UUID periodId) { return detail(periodId,AccountRole.CUSTOMER); }

    private ProvisionalPeriodListResult list(AccountRole role) {
        var actor=access.require(role); var today=access.today();
        if(role==AccountRole.CUSTOMER && !repository.hasActiveTenancy(actor.hostId(),actor.customerId(),today))
            return new ProvisionalPeriodListResult(List.of(),"NO_ACTIVE_TENANCY","Không có lượt thuê đang diễn ra để xem tạm tính");
        var periods=repository.periods(actor.hostId(),actor.customerId(),today);
        access.require(role);
        return new ProvisionalPeriodListResult(periods,periods.isEmpty()?"NO_UNCLOSED_PERIODS":null,
                periods.isEmpty()?"Không có kỳ tạm tính phù hợp":"Lấy danh sách kỳ tạm tính thành công");
    }
    private ProvisionalChargeDetailResponse detail(UUID id, AccountRole role) {
        if(id==null) throw new ProvisionalChargeException(HttpStatus.BAD_REQUEST,"MISSING_CONTEXT_FIELDS",
                "Vui lòng chọn đầy đủ phòng và kỳ cần xem tạm tính.");
        var actor=access.require(role);
        var source=repository.snapshot(id,actor.hostId(),actor.customerId()).orElseThrow(ProvisionalChargeException::missing);
        var s=source.snapshot(); var p=s.period();
        validateContext(p,actor,access.today());
        var items=new ArrayList<ChargeItemDetailDto>(); var quotes=new ArrayList<ChargeQuote>();
        var services=unique(s.services(),ProvisionalSnapshot.Service::id);
        var requirements=unique(s.requirements(),Requirement::roomServiceId);
        var readings=unique(s.readings(),Reading::roomServiceId);
        var usages=unique(s.usages(),Usage::roomServiceId);
        var revisions=unique(s.revisions(),Revision::id);
        for(var requirement:s.requirements()) {
            var service=services.get(requirement.roomServiceId()); var revision=revisions.get(requirement.roomRevisionId());
            if(service==null || service.method()!=ChargeMethod.METERED || !"METERED".equals(requirement.method())
                    || !p.id().equals(requirement.periodId()) || revision==null || !service.id().equals(revision.roomServiceConfigId())
                    || requirement.basisAt()==null || !revision.enabled() || revision.effectiveFrom()==null
                    || requirement.basisAt().isBefore(revision.effectiveFrom())
                    || revision.effectiveTo()!=null && !requirement.basisAt().isBefore(revision.effectiveTo()))
                throw ProvisionalChargeException.invalidSource();
        }
        for(var reading:s.readings()) {
            var requirement=requirements.get(reading.roomServiceId());
            if(!p.id().equals(reading.periodId()) || requirement==null || !requirement.id().equals(reading.requirementId()))
                throw ProvisionalChargeException.invalidSource();
        }
        for(var usage:s.usages()) {
            if(!p.id().equals(usage.periodId()) || !services.containsKey(usage.roomServiceId())
                    || usage.quantity()==null && usage.manualAmount()==null) throw ProvisionalChargeException.invalidSource();
        }
        var segments = s.segments().stream().collect(Collectors.groupingBy(Segment::readingId));
        var customNames=new ArrayList<String>();
        for(var service:s.services().stream().sorted(Comparator.comparing(ProvisionalSnapshot.Service::name)
                .thenComparing(ProvisionalSnapshot.Service::id)).toList()) {
            if(!p.hostId().equals(service.hostId()) || !p.roomId().equals(service.roomId()))
                throw ProvisionalChargeException.invalidSource();
            var resolved=pricing.resolve(service,p,s.revisions());
            var reading=readings.get(service.id()); var usage=usages.get(service.id());
            var requirement=requirements.get(service.id());
            if(!resolved.applicable()) {
                if(reading!=null || usage!=null || requirement!=null) throw ProvisionalChargeException.invalidSource();
                continue;
            }
            if(requirement!=null && !resolved.basisInstant().equals(requirement.basisAt())) throw ProvisionalChargeException.invalidSource();
            var meterSegments = reading == null ? List.<Segment>of() : segments.getOrDefault(reading.id(), List.of());
            var consumption = engine.segmentConsumption(p, reading, meterSegments);
            var quote=engine.quote(service,p,resolved.rate(),reading,usage,null,consumption);
            if(service.method()==ChargeMethod.CUSTOM && usage!=null && usage.manualAmount()!=null) customNames.add(service.name());
            String name=requirement==null?service.name():requirement.serviceName();
            String unit=requirement==null?service.unit():requirement.unit();
            quotes.add(quote);
            var c=quote.context(); var r=quote.resolvedRate();
            items.add(new ChargeItemDetailDto(ChargeItemType.SERVICE,quote.itemCode(),name,unit,
                    service.serviceId(),service.id(),null,quote.method(),reading==null?null:reading.startIndex(),
                    reading==null?null:meterSegments.isEmpty()?reading.endIndex():meterSegments.getLast().endIndex(),c.consumption(),c.quantity(),c.manualAmount(),r.unitPrice(),
                    c.prorateFactor(),r.basisDate(),r.pricingSource(),quote.amount(),quote.status(),quote.missingReason()));
        }
        engine.validateDuplicateSources(customNames,s.adjustments());
        unique(s.adjustments(),Adjustment::id);
        for(var adjustment:s.adjustments()) {
            if(!p.id().equals(adjustment.periodId())) throw ProvisionalChargeException.invalidSource();
            var q=engine.quoteAdjustment(adjustment); quotes.add(q);
            items.add(new ChargeItemDetailDto(ChargeItemType.valueOf(adjustment.type()),q.itemCode(),q.itemName(),q.unit(),
                    null,null,adjustment.id(),ChargeMethod.CUSTOM,null,null,null,null,adjustment.amount(),null,
                    q.context().prorateFactor(),null,null,q.amount(),q.status(),null));
        }
        var summary=ProvisionalSummaryDto.from(engine.summarize(quotes));
        // Recheck the authenticated scope before considering a conditional 304 in the controller.
        var finalActor=access.require(role);
        if(!actor.equals(finalActor)) throw ProvisionalChargeException.denied();
        var latest=repository.snapshot(id,actor.hostId(),actor.customerId()).orElseThrow(ProvisionalChargeException::missing);
        validateContext(latest.snapshot().period(),finalActor,access.today());
        if(!source.token().equals(latest.token())) throw ProvisionalChargeException.stale();
        return new ProvisionalChargeDetailResponse(p.id(),p.roomId(),p.roomCode(),p.buildingName(),p.fromDate(),p.toDate(),
                p.cycleStart(),p.cycleEnd(),p.status(),p.invoiceStatus(),p.contractId(),p.tenancyId(),p.tenancyFrom(),
                p.tenancyTo(),items,summary,source.token(),false);
    }
    private void validateContext(Period p, Actor actor, LocalDate today) {
        if(p==null || !actor.hostId().equals(p.hostId()) || !actor.hostId().equals(p.roomHostId())
                || !actor.hostId().equals(p.customerHostId()) || p.roomId()==null || p.buildingId()==null
                || p.contractId()==null || p.tenancyId()==null || p.rentalStatus()==null || p.tenancyFrom()==null
                || p.fromDate()==null || p.toDate()==null || p.fromDate().isBefore(p.tenancyFrom())
                || p.tenancyTo()!=null && p.toDate().isAfter(p.tenancyTo())) throw ProvisionalChargeException.invalidContext();
        if(actor.role()==AccountRole.CUSTOMER) {
            if(!actor.customerId().equals(p.customerId())) throw ProvisionalChargeException.missing();
            if(!"ACTIVE".equals(p.rentalStatus()) || p.contractStart()==null || p.contractStart().isAfter(today)
                    || p.tenancyFrom().isAfter(today) || p.tenancyTo()!=null && !today.isBefore(p.tenancyTo()))
                throw new ProvisionalChargeException(HttpStatus.FORBIDDEN,"TENANCY_TERMINATED_OR_MOVED",
                        "Phạm vi xem tạm tính đã thay đổi. Lượt thuê trước đó đã kết thúc.");
        }
        if(!"OPEN".equals(p.status()) || "ISSUED".equals(p.invoiceStatus())) throw ProvisionalChargeException.sealed();
        engine.calculateProrateFactor(p.fromDate(),p.toDate(),p.cycleStart(),p.cycleEnd(),false);
    }
    private static <T> Map<UUID,T> unique(List<T> source, Function<T,UUID> id) {
        try { return source.stream().collect(Collectors.toMap(id,Function.identity())); }
        catch(IllegalStateException | NullPointerException e) { throw ProvisionalChargeException.invalidSource(); }
    }
}
