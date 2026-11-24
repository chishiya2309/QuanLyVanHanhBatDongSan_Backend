package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.engine;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.ProvisionalFixtures.*;

class ProvisionalCalculationEngineTest {
    final ProvisionalCalculationEngine engine=new ProvisionalCalculationEngine();
    @Test void meteredPreservesDecimalsAndNeverProrates() {
        var q=engine.quote(service(ChargeMethod.METERED),period(),rate(ChargeMethod.METERED,3500L,true),reading("120.25","185.50"),null);
        assertEquals(228375L,q.amount()); assertEquals(new BigDecimal("65.25"),q.context().consumption());
        assertEquals(BigDecimal.ONE,q.context().prorateFactor());
    }
    @Test void missingMeterReadingAndPriceAreBothExplained() {
        var q=engine.quote(service(ChargeMethod.METERED),period(),rate(ChargeMethod.METERED,null,null),null,null);
        assertEquals(ItemChargeStatus.MISSING_DATA,q.status()); assertNull(q.amount());
        assertTrue(q.missingReason().contains("công tơ")); assertTrue(q.missingReason().contains("đơn giá"));
    }
    @Test void invalidRecordedReadingFailsInsteadOfBecomingMissing() {
        assertThrows(ProvisionalChargeException.class,()->engine.quote(service(ChargeMethod.METERED),period(),
                rate(ChargeMethod.METERED,10L,false),reading("4","3"),null));
    }
    @Test void fixedHalfUpAndDisabledProration() {
        var q=engine.quote(service(ChargeMethod.FIXED),period(),rate(ChargeMethod.FIXED,101L,true),null,null);
        assertEquals(51L,q.amount()); assertEquals(new BigDecimal("0.50000000"),q.context().prorateFactor());
        assertEquals(101L,engine.quote(service(ChargeMethod.FIXED),period(),rate(ChargeMethod.FIXED,101L,false),null,null).amount());
    }
    @Test void quantityUsesFractionalActualInputAndDoesNotDefaultMissing() {
        assertEquals(76L,engine.quote(service(ChargeMethod.QUANTITY),period(),rate(ChargeMethod.QUANTITY,101L,true),
                null,usage(new BigDecimal("1.5"),null)).amount());
        var q=engine.quote(service(ChargeMethod.QUANTITY),period(),rate(ChargeMethod.QUANTITY,101L,false),null,null);
        assertNull(q.amount()); assertNull(q.context().quantity()); assertEquals(ItemChargeStatus.MISSING_DATA,q.status());
    }
    @Test void customDoesNotRequirePriceOrProrationOrMultiply() {
        var q=engine.quote(service(ChargeMethod.CUSTOM),period(),rate(ChargeMethod.CUSTOM,null,null),null,usage(null,123L));
        assertEquals(123L,q.amount()); assertEquals(BigDecimal.ONE,q.context().prorateFactor());
        assertNull(engine.quote(service(ChargeMethod.CUSTOM),period(),rate(ChargeMethod.CUSTOM,null,null),null,null).amount());
    }
    @ParameterizedTest @EnumSource(ChargeMethod.class)
    void explicitZeroIsCalculated(ChargeMethod method) {
        var q=engine.quote(service(method),period(),rate(method,0L,false),
                method==ChargeMethod.METERED?reading("5.5","5.5"):null,
                method==ChargeMethod.QUANTITY?usage(BigDecimal.ZERO,null):method==ChargeMethod.CUSTOM?usage(null,0L):null);
        assertEquals(0L,q.amount()); assertEquals(ItemChargeStatus.CALCULATED,q.status()); assertNull(q.missingReason());
    }
    @Test void zeroRateDoesNotFillMissingQuantity() {
        assertNull(engine.quote(service(ChargeMethod.QUANTITY),period(),rate(ChargeMethod.QUANTITY,0L,false),null,null).amount());
    }
    @Test void missingProrationPolicyIsNotDefaulted() {
        var q=engine.quote(service(ChargeMethod.FIXED),period(),rate(ChargeMethod.FIXED,100L,null),null,null);
        assertNull(q.amount()); assertNull(q.context().prorateFactor());
    }
    @Test void feesDiscountsAndNegativeNetAreSigned() {
        assertEquals(20L,engine.quoteAdjustment(adjustment("FEE",20)).amount());
        var discount=engine.quoteAdjustment(adjustment("DISCOUNT",50));
        assertEquals(-50L,discount.amount()); assertEquals(-30L,engine.summarize(List.of(
                engine.quoteAdjustment(adjustment("FEE",20)),discount)).totalCalculatedAmount());
    }
    @Test void summaryDistinguishesEmptyFullPartialAndInsufficient() {
        var ok=engine.quoteAdjustment(adjustment("FEE",0));
        var missing=engine.quote(service(ChargeMethod.FIXED),period(),rate(ChargeMethod.FIXED,null,true),null,null);
        assertEquals(ProvisionalSummaryStatus.EMPTY,engine.summarize(List.of()).status());
        assertEquals(0L,engine.summarize(List.of()).totalCalculatedAmount());
        assertEquals(ProvisionalSummaryStatus.FULL,engine.summarize(List.of(ok)).status());
        assertEquals(ProvisionalSummaryStatus.PARTIAL,engine.summarize(List.of(ok,missing)).status());
        assertEquals(0L,engine.summarize(List.of(ok,missing)).totalCalculatedAmount());
        assertEquals(ProvisionalSummaryStatus.INSUFFICIENT_DATA,engine.summarize(List.of(missing)).status());
        assertNull(engine.summarize(List.of(missing)).totalCalculatedAmount());
    }
    @Test void roundEachIndependentItemBeforeSumming() {
        var q=engine.quote(service(ChargeMethod.FIXED),period(),rate(ChargeMethod.FIXED,1L,true),null,null);
        assertEquals(2L,engine.summarize(List.of(q,q)).totalCalculatedAmount());
    }
    @Test void duplicateSourceMatchesUc38AndIgnoresDiscounts() {
        assertThrows(ProvisionalChargeException.class,()->engine.validateDuplicateSources(List.of(" service "),List.of(adjustment("FEE",10))));
        assertDoesNotThrow(()->engine.validateDuplicateSources(List.of(" service "),List.of(adjustment("DISCOUNT",10))));
    }
    @Test void methodMismatchNegativeQuantityAndOverflowFail422() {
        assertThrows(ProvisionalChargeException.class,()->engine.quote(service(ChargeMethod.FIXED),period(),
                rate(ChargeMethod.FIXED,1L,false),null,usage(BigDecimal.ONE,null)));
        assertThrows(ProvisionalChargeException.class,()->engine.quote(service(ChargeMethod.QUANTITY),period(),
                rate(ChargeMethod.QUANTITY,1L,false),null,usage(BigDecimal.ONE.negate(),null)));
        var ex=assertThrows(ProvisionalChargeException.class,()->engine.quote(service(ChargeMethod.METERED),period(),
                rate(ChargeMethod.METERED,Long.MAX_VALUE,false),reading("0","2"),null));
        assertEquals(422,ex.getStatus().value());
        assertThrows(ProvisionalChargeException.class,()->engine.summarize(List.of(
                engine.quoteAdjustment(adjustment("FEE",Long.MAX_VALUE)),engine.quoteAdjustment(adjustment("FEE",1)))));
    }
    @Test void invalidPeriodFailsEvenWhenProrationDisabled() {
        assertThrows(ProvisionalChargeException.class,()->engine.calculateProrateFactor(LocalDate.now(),LocalDate.now(),LocalDate.now(),LocalDate.now(),false));
    }
    @Test void validNetTotalDoesNotOverflowBecausePositiveItemsWereListedFirst() {
        assertEquals(Long.MAX_VALUE,engine.summarize(List.of(engine.quoteAdjustment(adjustment("FEE",Long.MAX_VALUE)),
                engine.quoteAdjustment(adjustment("FEE",1)),engine.quoteAdjustment(adjustment("DISCOUNT",1)))).totalCalculatedAmount());
    }
}
