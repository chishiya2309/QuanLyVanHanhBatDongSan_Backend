package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.engine.HistoricalPricingResolver;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.engine.ProvisionalCalculationEngine;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalChargeRepository.Source;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalSnapshot;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalSnapshot.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService.*;

class InvoiceDraftCalculatorTest {
    private static final LocalDate START = LocalDate.of(2024, 2, 1);
    private static final Instant BEFORE_CYCLE = Instant.parse("2024-01-01T00:00:00Z");
    private static final Instant DURING_CYCLE = Instant.parse("2024-02-09T17:00:00Z");
    private final UUID host = UUID.randomUUID();
    private final UUID room = UUID.randomUUID();
    private final UUID periodId = UUID.randomUUID();
    private final InvoiceDraftCalculator calculator = new InvoiceDraftCalculator(new HistoricalPricingResolver(), new ProvisionalCalculationEngine());

    @ParameterizedTest
    @ValueSource(ints = {28, 29, 30, 31})
    void proratesUsingTheRecordedCycleAndRoundsEachLine(int cycleDays) {
        var snapshot = snapshot(START.plusDays(1), START.plusDays(2), cycleDays, List.of(), List.of(), List.of());
        var fee = new ManualLine(UUID.randomUUID(), "Phí", Kind.FEE, null, null, new BigDecimal("0.5"), "Đã duyệt");
        var result = calculator.calculate(source(snapshot, BigDecimal.valueOf(cycleDays).multiply(new BigDecimal("10.5"))), List.of(fee));
        assertEquals(Status.COMPLETE, result.status());
        assertEquals(12L, result.total());
        assertEquals(11L, result.lines().getFirst().value().amount());
    }

    @Test
    void historicalPriceAndUsageRemainDeterministic() {
        var service = service(ChargeMethod.QUANTITY);
        var oldPrice = revision(service, BEFORE_CYCLE, DURING_CYCLE, 3);
        var newPrice = revision(service, DURING_CYCLE, null, 99);
        var usage = new Usage(UUID.randomUUID(), periodId, service.id(), new BigDecimal("2.5"), null);
        var input = snapshot(START, START.plusDays(29), 29, List.of(service), List.of(newPrice, oldPrice), List.of(usage));
        var calculated = calculator.calculate(source(input, BigDecimal.ZERO), List.of());
        var reordered = new ProvisionalSnapshot(input.period(), input.services(), List.of(oldPrice, newPrice),
            input.requirements(), input.readings(), input.usages(), input.adjustments());
        assertEquals(calculated, calculator.calculate(source(reordered, BigDecimal.ZERO), List.of()));
        assertEquals(8L, calculated.total());
    }

    @Test
    void proratesRecurringFeesAcrossAnInactivePartOfTheCycle() {
        var service = service(ChargeMethod.FIXED);
        Instant pause = Instant.parse("2024-02-09T17:00:00Z");
        Instant resume = Instant.parse("2024-02-14T17:00:00Z");
        var prices = List.of(revision(service, BEFORE_CYCLE, null, 290),
            new Revision(UUID.randomUUID(), null, service.id(), null, BEFORE_CYCLE, pause, null, null, true),
            new Revision(UUID.randomUUID(), null, service.id(), null, pause, resume, null, null, false),
            new Revision(UUID.randomUUID(), null, service.id(), null, resume, null, null, null, true));
        var input = snapshot(START, START.plusDays(29), 29, List.of(service), prices, List.of());
        var result = calculator.calculate(source(input, BigDecimal.ZERO), List.of());
        assertEquals(240L, result.total());
    }

    @Test
    void missingUsageIsNotZeroAndKeepsTheKnownSubtotal() {
        var service = service(ChargeMethod.QUANTITY);
        var input = snapshot(START, START.plusDays(29), 29, List.of(service),
            List.of(revision(service, BEFORE_CYCLE, null, 10)), List.of());
        var calculated = calculator.calculate(source(input, BigDecimal.TEN), List.of());
        assertEquals(Status.INCOMPLETE, calculated.status());
        assertNull(calculated.total());
        assertEquals(10L, calculated.subtotal());
        assertNull(calculated.lines().getLast().value().amount());
    }

    @Test
    void zeroIsCompleteAndNegativeTotalIsInvalid() {
        var input = snapshot(START, START.plusDays(29), 29, List.of(), List.of(), List.of());
        var discount = new ManualLine(UUID.randomUUID(), "Giảm trừ", Kind.DISCOUNT, null, null, BigDecimal.TEN, "Đã duyệt");
        assertEquals(0L, calculator.calculate(source(input, BigDecimal.TEN), List.of(discount)).total());
        var invalid = calculator.calculate(source(input, BigDecimal.ONE), List.of(discount));
        assertEquals(Status.INVALID, invalid.status());
        assertNull(invalid.total());
        assertEquals("NEGATIVE_TOTAL", invalid.issues().getFirst().code());
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "uc4849.benchmark", matches = "true")
    void measuresPureCalculation() {
        var services = java.util.stream.IntStream.range(0, 20).mapToObj(i -> service(ChargeMethod.FIXED)).toList();
        var prices = services.stream().map(service -> revision(service, BEFORE_CYCLE, null, 100)).toList();
        var input = source(snapshot(START, START.plusDays(29), 29, services, prices, List.of()), BigDecimal.TEN);
        for (int i = 0; i < 200; i++) calculator.calculate(input, List.of());
        var samples = new long[1_000];
        for (int i = 0; i < samples.length; i++) {
            long begin = System.nanoTime();
            assertEquals(2_010L, calculator.calculate(input, List.of()).total());
            samples[i] = System.nanoTime() - begin;
        }
        java.util.Arrays.sort(samples);
        System.out.printf(java.util.Locale.ROOT, "UC49 benchmark: pure calculation p95 %.2f ms (n=1000, 20 services)%n",
            samples[949] / 1_000_000d);
    }

    private Service service(ChargeMethod method) {
        return new Service(UUID.randomUUID(), room, UUID.randomUUID(), host, "Dịch vụ", "lượt", method, BEFORE_CYCLE, null);
    }

    private Revision revision(Service service, Instant from, Instant to, long amount) {
        return new Revision(UUID.randomUUID(), service.serviceId(), null, null, from, to, BigDecimal.valueOf(amount), true, true);
    }

    private ProvisionalSnapshot snapshot(LocalDate from, LocalDate to, int cycleDays,
                                         List<Service> services, List<Revision> prices, List<Usage> usages) {
        var period = new Period(periodId, UUID.randomUUID(), from, to, START, START.plusDays(cycleDays), "OPEN", 0,
            UUID.randomUUID(), host, UUID.randomUUID(), host, host, room, "P1", UUID.randomUUID(), "Nhà A",
            "TERMINATED", from, from, to, "DRAFT");
        return new ProvisionalSnapshot(period, services, prices, List.of(), List.of(), usages, List.of());
    }

    private Source source(ProvisionalSnapshot snapshot, BigDecimal rent) {
        return new Source(snapshot, "token", Map.of("period", "v1", "revisions", "v2"), rent);
    }
}
