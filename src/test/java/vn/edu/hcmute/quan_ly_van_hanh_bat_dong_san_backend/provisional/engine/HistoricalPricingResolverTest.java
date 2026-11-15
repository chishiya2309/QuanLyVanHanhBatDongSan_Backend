package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.engine;

import org.junit.jupiter.api.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalSnapshot.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.ProvisionalFixtures.*;

class HistoricalPricingResolverTest {
    final HistoricalPricingResolver resolver=new HistoricalPricingResolver();
    final Instant first=Instant.parse("2026-01-01T00:00:00Z");
    final Instant boundary=Instant.parse("2026-10-31T17:00:00Z");
    @Test void independentlyInheritsPriceAndProrateAndPreservesZeroFalse() {
        var revisions=List.of(revision("ROOM",0L,null,true,first,null),
                revision("BUILDING",200L,false,true,first,null),revision("CATALOG",300L,true,true,first,null));
        var r=resolver.resolve(service(ChargeMethod.FIXED),period(),revisions).rate();
        assertEquals(0L,r.unitPrice()); assertEquals(false,r.prorate()); assertEquals("ROOM",r.pricingSource());
        assertEquals(3,r.revisionIds().size()); assertEquals("2026-11-01",r.basisDate().toString());
    }
    @Test void fallsBackThroughBuildingThenCatalog() {
        var b=resolver.resolve(service(ChargeMethod.FIXED),period(),List.of(revision("ROOM",null,null,true,first,null),
                revision("BUILDING",200L,null,true,first,null),revision("CATALOG",300L,true,true,first,null))).rate();
        assertEquals(200L,b.unitPrice()); assertEquals(true,b.prorate()); assertEquals("BUILDING",b.pricingSource());
        var c=resolver.resolve(service(ChargeMethod.FIXED),period(),List.of(revision("CATALOG",300L,true,true,first,null))).rate();
        assertEquals(300L,c.unitPrice()); assertEquals("CATALOG",c.pricingSource());
    }
    @Test void effectiveIntervalsAreHalfOpenAndNeverUseCurrentPriceForOldPeriod() {
        var old=revision("CATALOG",100L,true,true,first,boundary);
        var next=revision("CATALOG",200L,false,true,boundary,null);
        assertEquals(200L,resolver.resolve(service(ChargeMethod.FIXED),period(),List.of(old,next)).rate().unitPrice());
        var future=revision("CATALOG",999L,false,true,Instant.parse("2026-12-01T00:00:00Z"),null);
        assertNull(resolver.resolve(service(ChargeMethod.FIXED),period(),List.of(future)).rate().unitPrice());
    }
    @Test void usesExactAppliedInstantForMidCycleApplication() {
        var s=service(ChargeMethod.FIXED);
        var applied=Instant.parse("2026-11-20T08:30:00Z");
        s=new Service(s.id(),s.roomId(),s.serviceId(),s.hostId(),s.name(),s.unit(),s.method(),applied,s.buildingServiceConfigId());
        var r=resolver.resolve(s,period(),List.of(revision("CATALOG",500L,true,true,applied,null)));
        assertEquals(applied,r.basisInstant()); assertEquals("2026-11-20",r.rate().basisDate().toString());
    }
    @Test void disabledRoomAndFutureApplicationAreNotApplicable() {
        assertFalse(resolver.resolve(service(ChargeMethod.FIXED),period(),List.of(revision("ROOM",null,null,false,first,null))).applicable());
        var s=service(ChargeMethod.FIXED);
        s=new Service(s.id(),s.roomId(),s.serviceId(),s.hostId(),s.name(),s.unit(),s.method(),
                Instant.parse("2026-11-30T17:00:00Z"),s.buildingServiceConfigId());
        assertFalse(resolver.resolve(s,period(),List.of()).applicable());
    }
    @Test void disabledBuildingDoesNotSupplyPrice() {
        assertEquals("CATALOG",resolver.resolve(service(ChargeMethod.FIXED),period(),List.of(
                revision("BUILDING",100L,false,false,first,null),revision("CATALOG",200L,true,true,first,null))).rate().pricingSource());
    }
    @Test void overlappingHistoryFailsRatherThanPickingArbitrarily() {
        assertThrows(ProvisionalChargeException.class,()->resolver.resolve(service(ChargeMethod.FIXED),period(),List.of(
                revision("CATALOG",100L,true,true,first,null),revision("CATALOG",200L,true,true,boundary,null))));
    }
    @Test void malformedRecordedCatalogRevisionIsInvalidRatherThanMissingInput() {
        assertThrows(ProvisionalChargeException.class,()->resolver.resolve(service(ChargeMethod.FIXED),period(),
                List.of(revision("CATALOG",null,true,true,first,null))));
    }
}
