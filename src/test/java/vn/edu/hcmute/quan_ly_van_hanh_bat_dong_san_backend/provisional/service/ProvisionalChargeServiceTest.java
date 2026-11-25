package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.service;

import org.junit.jupiter.api.*;
import org.mockito.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.dto.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.engine.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalSnapshot.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.service.impl.ProvisionalChargeServiceImpl;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.ProvisionalFixtures.*;

class ProvisionalChargeServiceTest {
    ProvisionalAccess access=mock(ProvisionalAccess.class);
    ProvisionalChargeRepository repository=mock(ProvisionalChargeRepository.class);
    ProvisionalChargeService service=new ProvisionalChargeServiceImpl(access,repository,new HistoricalPricingResolver(),new ProvisionalCalculationEngine());
    @BeforeEach void setup() {
        when(access.today()).thenReturn(LocalDate.parse("2026-11-20"));
        when(access.require(AccountRole.HOST)).thenReturn(new ProvisionalAccess.Actor(UUID.randomUUID(),HOST,null,AccountRole.HOST));
        when(access.require(AccountRole.CUSTOMER)).thenReturn(new ProvisionalAccess.Actor(UUID.randomUUID(),HOST,CUSTOMER,AccountRole.CUSTOMER));
    }
    ProvisionalSnapshot snapshot(Period p) { return new ProvisionalSnapshot(p,List.of(),List.of(),List.of(),List.of(),List.of(),List.of()); }
    ProvisionalChargeRepository.Source source(Period p,String token) { return new ProvisionalChargeRepository.Source(snapshot(p),token,Map.of(),null); }
    void hostSource(ProvisionalChargeRepository.Source source) { when(repository.snapshot(PERIOD,HOST,null)).thenReturn(Optional.of(source)); }
    @Test void hostCanReadEndedTenancyAndEmptySummary() {
        var p=change(period(),"OPEN",null,"TERMINATED",LocalDate.parse("2026-12-01"));
        hostSource(source(p,"same"));
        var detail=service.getHostProvisionalDetail(PERIOD);
        assertEquals("EMPTY",detail.summary().status().name()); assertEquals(0L,detail.summary().totalAmount());
        verify(repository,times(2)).snapshot(PERIOD,HOST,null);
    }
    @Test void listsDistinguishNoCurrentTenancyAndNoOpenPeriods() {
        var none=service.getCustomerUnclosedPeriods(); assertEquals("NO_ACTIVE_TENANCY",none.code());
        when(repository.hasActiveTenancy(HOST,CUSTOMER,access.today())).thenReturn(true);
        when(repository.periods(HOST,CUSTOMER,access.today())).thenReturn(List.of());
        assertEquals("NO_UNCLOSED_PERIODS",service.getCustomerUnclosedPeriods().code());
    }
    @Test void changingSnapshotWithinRequestIs409() {
        var p=period();
        when(repository.snapshot(PERIOD,HOST,null)).thenReturn(Optional.of(source(p,"a")),Optional.of(source(p,"b")));
        assertEquals("CONTEXT_STALE_CONCURRENCY_CONFLICT",assertThrows(ProvisionalChargeException.class,
                ()->service.getHostProvisionalDetail(PERIOD)).getCode());
    }
    @Test void sealingDuringCalculationIsSpecific409() {
        when(repository.snapshot(PERIOD,HOST,null)).thenReturn(Optional.of(source(period(),"a")),
                Optional.of(source(change(period(),"SEALED",null,"ACTIVE",null),"b")));
        assertEquals("PERIOD_SEALED_OR_INVOICE_ISSUED",assertThrows(ProvisionalChargeException.class,
                ()->service.getHostProvisionalDetail(PERIOD)).getCode());
    }
    @Test void issuedInvoiceBlocksDetail() {
        hostSource(source(change(period(),"OPEN","ISSUED","ACTIVE",null),"a"));
        assertEquals(409,assertThrows(ProvisionalChargeException.class,()->service.getHostProvisionalDetail(PERIOD)).getStatus().value());
    }
    @Test void tenancyEndIsExclusiveEvenForPreviouslyKnownToken() {
        when(access.today()).thenReturn(LocalDate.parse("2026-12-01"));
        when(repository.snapshot(PERIOD,HOST,CUSTOMER)).thenReturn(Optional.of(source(change(period(),"OPEN",null,"ACTIVE",
                LocalDate.parse("2026-12-01")),"a")));
        assertEquals("TENANCY_TERMINATED_OR_MOVED",assertThrows(ProvisionalChargeException.class,
                ()->service.getCustomerProvisionalDetail(PERIOD)).getCode());
    }
    @Test void lostSessionAtFinalCheckDoesNotReturnCalculatedResult() {
        hostSource(source(period(),"a"));
        when(access.require(AccountRole.HOST)).thenReturn(new ProvisionalAccess.Actor(UUID.randomUUID(),HOST,null,AccountRole.HOST))
                .thenThrow(ProvisionalChargeException.session());
        assertEquals(401,assertThrows(ProvisionalChargeException.class,()->service.getHostProvisionalDetail(PERIOD)).getStatus().value());
    }
    @Test void missingPeriodAndNullContextAreExplicitErrors() {
        when(repository.snapshot(PERIOD,HOST,null)).thenReturn(Optional.empty());
        assertEquals(404,assertThrows(ProvisionalChargeException.class,()->service.getHostProvisionalDetail(PERIOD)).getStatus().value());
        assertEquals(400,assertThrows(ProvisionalChargeException.class,()->service.getHostProvisionalDetail(null)).getStatus().value());
    }
    @Test void usageMethodMismatchIsRejected() {
        var s=new ProvisionalSnapshot(period(),List.of(service(ChargeMethod.FIXED)),List.of(),List.of(),List.of(),
                List.of(usage(java.math.BigDecimal.ONE,null)),List.of());
        hostSource(new ProvisionalChargeRepository.Source(s,"a",Map.of(),null));
        assertEquals(422,assertThrows(ProvisionalChargeException.class,()->service.getHostProvisionalDetail(PERIOD)).getStatus().value());
    }
    private Period change(Period p,String status,String invoice,String rentalStatus,LocalDate tenancyTo) {
        return new Period(p.id(),p.tenancyId(),p.fromDate(),p.toDate(),p.cycleStart(),p.cycleEnd(),status,p.version(),p.contractId(),
                p.hostId(),p.customerId(),p.roomHostId(),p.customerHostId(),p.roomId(),p.roomCode(),p.buildingId(),p.buildingName(),
                rentalStatus,p.contractStart(),p.tenancyFrom(),tenancyTo,invoice);
    }
}
