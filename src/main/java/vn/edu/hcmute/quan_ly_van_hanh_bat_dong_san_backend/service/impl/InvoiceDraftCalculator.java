package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.engine.HistoricalPricingResolver;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.engine.ProvisionalCalculationEngine;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model.ChargeQuote;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalChargeRepository.Source;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalSnapshot;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalSnapshot.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceIssuanceService;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDraftService.*;

@Component
@RequiredArgsConstructor
public class InvoiceDraftCalculator {
    private final HistoricalPricingResolver pricing;
    private final ProvisionalCalculationEngine engine;

    Calculation calculate(Source source, List<ManualLine> manual) {
        var lines = new ArrayList<Line>();
        var issues = new ArrayList<Issue>();

        var period = source.snapshot().period();
        long actual = ChronoUnit.DAYS.between(period.fromDate(), period.toDate());
        long cycle = ChronoUnit.DAYS.between(period.cycleStart(), period.cycleEnd());
        var rent = source.rent();
        if (cycle <= 0 || actual <= 0 || actual > cycle || rent != null && rent.signum() < 0) {
            issues.add(new Issue("INVALID_RENT_BASIS", Status.INVALID, "rent", "Khoảng tính phí hoặc giá thuê không hợp lệ."));
        } else if (rent == null) {
            issues.add(new Issue("MISSING_RENT", Status.INCOMPLETE, "rent", "Thiếu giá thuê của kỳ."));
        } else {
            var numerator = BigDecimal.valueOf(actual);
            var denominator = BigDecimal.valueOf(cycle);
            try {
                long amount = rent.multiply(numerator).divide(denominator, 0, RoundingMode.HALF_UP).longValueExact();
                lines.add(new Line("rent", new InvoiceIssuanceService.Line("Tiền thuê",
                    numerator.divide(denominator, MathContext.DECIMAL128), rent, amount,
                    Map.of("billableDays", actual, "cycleDays", cycle, "fromDate", period.fromDate(),
                        "toDateExclusive", period.toDate(), "tenancyId", period.tenancyId()))));
            } catch (ArithmeticException error) {
                issues.add(new Issue("AMOUNT_OUT_OF_RANGE", Status.INVALID, "rent", "Tiền thuê vượt giới hạn lưu trữ."));
            }
        }
        var waiver = source.snapshot().rentWaiver();
        boolean rentWaived = waiver != null && waiver.active();
        if (rentWaived && !lines.isEmpty()) {
            long rentAmount = lines.getFirst().value().amount();
            lines.add(new Line("rent-waiver:" + period.id(), new InvoiceIssuanceService.Line("Miễn tiền thuê",
                null, null, -rentAmount, Map.of("discountType", "RENT_WAIVER", "waiver", waiver, "rentLineKey", "rent"))));
        }
        appendSourceLines(source.snapshot(), lines, issues, rentWaived);
        var seen = new HashSet<UUID>();
        for (var item : manual.stream().sorted(Comparator.comparing(ManualLine::id)).toList()) {
            String key = "manual:" + item.id();
            if (!seen.add(item.id())) {
                issues.add(new Issue("DUPLICATE_MANUAL_LINE", Status.INVALID, key, "Dòng thủ công bị trùng."));
                continue;
            }
            if (rentWaived && item.kind() == Kind.RENT_DISCOUNT) {
                issues.add(rentDiscountConflict(key));
                continue;
            }
            try {
                var amount = item.amount() == null ? item.quantity().multiply(item.unitPrice()) : item.amount();
                long rounded = amount.setScale(0, RoundingMode.HALF_UP).longValueExact();
                lines.add(new Line(key, new InvoiceIssuanceService.Line(item.name(), item.quantity(),
                    item.unitPrice(), item.kind() == Kind.FEE ? rounded : -rounded, item)));
            } catch (ArithmeticException error) {
                issues.add(new Issue("AMOUNT_OUT_OF_RANGE", Status.INVALID, key, "Thành tiền vượt giới hạn lưu trữ."));
            }
        }
        var amounts = lines.stream().map(line -> line.value().amount()).filter(Objects::nonNull).toList();
        Long sum = null;
        try {
            if (!amounts.isEmpty()) sum = amounts.stream().map(BigInteger::valueOf)
                .reduce(BigInteger.ZERO, BigInteger::add).longValueExact();
            if (issues.isEmpty() && sum != null && sum < 0)
                issues.add(new Issue("NEGATIVE_TOTAL", Status.INVALID, "total", "Tổng hóa đơn không được âm."));
        } catch (ArithmeticException error) {
            issues.add(new Issue("TOTAL_OUT_OF_RANGE", Status.INVALID, "total", "Tổng tiền vượt giới hạn lưu trữ."));
        }
        Status status = issues.stream().anyMatch(issue -> issue.status() == Status.INVALID) ? Status.INVALID
            : issues.isEmpty() ? Status.COMPLETE : Status.INCOMPLETE;
        return new Calculation(status, status == Status.COMPLETE ? sum : null,
            status == Status.COMPLETE ? null : sum, List.copyOf(lines), List.copyOf(issues), fingerprint(source), source.billingVersions(), List.copyOf(manual));
    }

    static String fingerprint(Source source) {
        var versions = new TreeMap<>(source.billingVersions());
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(versions.toString().getBytes(StandardCharsets.UTF_8));
            return "UC49-v1:" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 unavailable", error);
        }
    }

    private void appendSourceLines(ProvisionalSnapshot data, List<Line> lines, List<Issue> issues, boolean rentWaived) {
        var segments = data.segments().stream().collect(Collectors.groupingBy(Segment::readingId));
        var readings = new HashMap<UUID, Reading>();
        data.readings().forEach(reading -> readings.put(reading.roomServiceId(), reading));
        var requirements = new HashMap<UUID, Requirement>();
        data.requirements().forEach(requirement -> requirements.put(requirement.roomServiceId(), requirement));
        var usages = new HashMap<UUID, Usage>();
        data.usages().forEach(usage -> usages.put(usage.roomServiceId(), usage));
        var serviceIds = new HashSet<UUID>();
        var customNames = new HashSet<String>();
        for (var service : data.services().stream().sorted(Comparator.comparing(Service::id)).toList()) {
            String key = "service:" + service.id();
            try {
                if (!serviceIds.add(service.id()) || !data.period().hostId().equals(service.hostId())
                    || !data.period().roomId().equals(service.roomId())) throw ProvisionalChargeException.invalidSource();
                var recurring = service.method() == ChargeMethod.FIXED || service.method() == ChargeMethod.QUANTITY
                    ? pricing.resolveRecurring(service, data.period(), data.revisions()) : null;
                var resolved = recurring == null ? pricing.resolve(service, data.period(), data.revisions()) : recurring.pricing();
                var reading = readings.remove(service.id());
                var usage = usages.remove(service.id());
                var requirement = requirements.remove(service.id());
                if (!resolved.applicable() || recurring != null && recurring.billableDays() == 0) {
                    if (reading != null || usage != null || requirement != null) throw ProvisionalChargeException.invalidSource();
                    continue;
                }
                if (requirement != null && (service.method() != ChargeMethod.METERED
                    || !data.period().id().equals(requirement.periodId())
                    || !resolved.basisInstant().equals(requirement.basisAt())
                    || !resolved.rate().revisionIds().contains(requirement.roomRevisionId()))
                    || reading != null && (requirement == null || !data.period().id().equals(reading.periodId())
                        || !requirement.id().equals(reading.requirementId()))
                    || usage != null && !data.period().id().equals(usage.periodId())) {
                    throw ProvisionalChargeException.invalidSource();
                }
                var meterSegments = reading == null ? List.<Segment>of() : segments.getOrDefault(reading.id(), List.of());
                var consumption = engine.segmentConsumption(data.period(), reading, meterSegments);
                Long billableDays = recurring == null ? null : recurring.billableDays();
                var quote = engine.quote(service, data.period(), resolved.rate(), reading, usage, billableDays, consumption);
                if (service.method() == ChargeMethod.CUSTOM && quote.amount() != null)
                    customNames.add(service.name().strip().toLowerCase(Locale.ROOT));
                var basis = new LinkedHashMap<String, Object>();
                basis.put("serviceId", service.serviceId());
                basis.put("roomServiceId", service.id());
                basis.put("method", service.method());
                basis.put("unit", service.unit());
                if (billableDays != null) {
                    basis.put("billableDays", billableDays);
                    basis.put("cycleDays", ChronoUnit.DAYS.between(data.period().cycleStart(), data.period().cycleEnd()));
                }
                basis.put("rate", resolved.rate());
                if (service.method() == ChargeMethod.METERED) {
                    basis.putAll(meterBasis(data.period(), service));
                    basis.put("reading", reading);
                    basis.put("segments", meterSegments);
                }
                basis.put("usage", usage);
                basis.put("context", quote.context());
                appendQuote(key, quote, basis, lines, issues);
            } catch (ProvisionalChargeException error) {
                appendInvalid(key, service.name(), error, lines, issues,
                    service.method() == ChargeMethod.METERED ? meterBasis(data.period(), service) : null);
            }
        }
        for (var id : new TreeSet<>(readings.keySet())) issues.add(orphan("reading:" + id));
        for (var id : new TreeSet<>(requirements.keySet())) issues.add(orphan("requirement:" + id));
        for (var id : new TreeSet<>(usages.keySet())) issues.add(orphan("usage:" + id));
        var seen = new HashSet<UUID>();
        for (var adjustment : data.adjustments().stream().sorted(Comparator.comparing(Adjustment::id)).toList()) {
            String key = "adjustment:" + adjustment.id();
            try {
                if (!seen.add(adjustment.id()) || !data.period().id().equals(adjustment.periodId()))
                    throw ProvisionalChargeException.invalidSource();
                if (rentWaived && Boolean.TRUE.equals(adjustment.rentDiscount())) {
                    issues.add(rentDiscountConflict(key));
                    continue;
                }
                var quote = engine.quoteAdjustment(adjustment);
                if ("FEE".equals(adjustment.type()) && customNames.contains(adjustment.description().strip().toLowerCase(Locale.ROOT))) {
                    issues.add(new Issue("DUPLICATE_ADJUSTMENT", Status.INVALID, key, "Khoản điều chỉnh trùng khoản phí dịch vụ đã ghi nhận."));
                    lines.add(new Line(key, new InvoiceIssuanceService.Line(adjustment.description(), null, null, null, adjustment)));
                } else {
                    appendQuote(key, quote, adjustment, lines, issues);
                }
            } catch (ProvisionalChargeException error) {
                appendInvalid(key, adjustment.description(), error, lines, issues, null);
            }
        }
    }

    private void appendQuote(String key, ChargeQuote quote, Object basis, List<Line> lines, List<Issue> issues) {
        if (quote.amount() == null)
            issues.add(new Issue("MISSING_CHARGE_DATA", Status.INCOMPLETE, key, quote.missingReason()));
        var context = quote.context();
        lines.add(new Line(key, new InvoiceIssuanceService.Line(quote.itemName(),
            context.consumption() == null ? context.quantity() : context.consumption(),
            quote.resolvedRate() == null || quote.resolvedRate().unitPrice() == null ? null
                : BigDecimal.valueOf(quote.resolvedRate().unitPrice()), quote.amount(), basis)));
    }

    private void appendInvalid(String key, String name, ProvisionalChargeException error,
                               List<Line> lines, List<Issue> issues, Object basis) {
        issues.add(new Issue(error.getCode(), Status.INVALID, key, error.getMessage()));
        if (lines.stream().noneMatch(line -> line.key().equals(key)))
            lines.add(new Line(key, new InvoiceIssuanceService.Line(name, null, null, null, basis)));
    }

    private Map<String, Object> meterBasis(Period period, Service service) {
        return Map.of("roomServiceId", service.id(), "meterReadingPath", "/api/v1/billing-periods/"
            + period.id() + "/meter-readings/" + service.id() + "/segments");
    }

    private Issue rentDiscountConflict(String key) {
        return new Issue("RENT_DISCOUNT_CONFLICT", Status.INVALID, key, "Kỳ đã có một khoản miễn hoặc giảm tiền thuê.");
    }

    private Issue orphan(String key) {
        return new Issue("INVALID_SOURCE_LINK", Status.INVALID, key, "Dữ liệu không gắn với dịch vụ của kỳ.");
    }

}
