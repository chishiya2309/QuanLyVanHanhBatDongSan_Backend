package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.engine;

import org.springframework.stereotype.Component;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalSnapshot.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;
import java.math.*;
import java.time.LocalDate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Component
public class ProvisionalCalculationEngine {
    public BigDecimal calculateProrateFactor(LocalDate from, LocalDate to, LocalDate cycleStart,
            LocalDate cycleEnd, Boolean enabled) {
        if(from==null || to==null || cycleStart==null || cycleEnd==null
                || !from.isBefore(to) || cycleStart.isAfter(from) || to.isAfter(cycleEnd))
            throw ProvisionalChargeException.invalidSource();
        if(Boolean.FALSE.equals(enabled)) return BigDecimal.ONE;
        long actual=ChronoUnit.DAYS.between(from,to),cycle=ChronoUnit.DAYS.between(cycleStart,cycleEnd);
        if(cycle<=0) throw ProvisionalChargeException.invalidSource();
        return actual>=cycle?BigDecimal.ONE:BigDecimal.valueOf(actual).divide(BigDecimal.valueOf(cycle),8,RoundingMode.HALF_UP);
    }
    public ChargeQuote quote(Service service, Period period, ResolvedRate rate, Reading reading, Usage usage) {
        return quote(service, period, rate, reading, usage, null, null);
    }

    public ChargeQuote quote(Service service, Period period, ResolvedRate rate, Reading reading, Usage usage,
                             Long billableServiceDays, BigDecimal confirmedConsumption) {
        var method=service.method();
        if(method==null || rate==null || rate.method()!=method) throw ProvisionalChargeException.invalidSource();
        if(reading!=null && method!=ChargeMethod.METERED) throw ProvisionalChargeException.invalidSource();
        if(usage!=null && (method!=ChargeMethod.QUANTITY && method!=ChargeMethod.CUSTOM
                || usage.quantity()!=null && usage.manualAmount()!=null
                || method==ChargeMethod.QUANTITY && usage.manualAmount()!=null
                || method==ChargeMethod.CUSTOM && usage.quantity()!=null)) throw ProvisionalChargeException.invalidSource();
        if(rate.unitPrice()!=null && rate.unitPrice()<0) throw ProvisionalChargeException.invalidSource();
        BigDecimal quantity=usage==null?null:usage.quantity(), consumption=null;
        Long manual=usage==null?null:usage.manualAmount();
        if(quantity!=null && quantity.signum()<0 || manual!=null && manual<0) throw ProvisionalChargeException.invalidSource();
        BigDecimal factor=BigDecimal.ONE;
        // Validate period dates even for methods that do not use proration.
        calculateProrateFactor(period.fromDate(),period.toDate(),period.cycleStart(),period.cycleEnd(),false);
        long cycleDays = ChronoUnit.DAYS.between(period.cycleStart(), period.cycleEnd());
        if (billableServiceDays != null && (billableServiceDays < 0 || billableServiceDays > cycleDays))
            throw ProvisionalChargeException.invalidSource();
        var missing=new ArrayList<String>();
        if(method!=ChargeMethod.CUSTOM && rate.unitPrice()==null)
            missing.add(method==ChargeMethod.FIXED?"Thiếu lịch sử đơn giá dịch vụ cố định":"Thiếu lịch sử đơn giá áp dụng tại thời điểm căn cứ kỳ");
        if(method==ChargeMethod.FIXED || method==ChargeMethod.QUANTITY) {
            if(rate.prorate()==null) { factor=null; missing.add("Thiếu lịch sử chính sách tính ngày lẻ"); }
            else if (Boolean.TRUE.equals(rate.prorate()) && billableServiceDays != null)
                factor = BigDecimal.valueOf(billableServiceDays).divide(BigDecimal.valueOf(cycleDays), MathContext.DECIMAL128);
            else factor=calculateProrateFactor(period.fromDate(),period.toDate(),period.cycleStart(),period.cycleEnd(),rate.prorate());
        }
        switch(method) {
            case METERED -> {
                if(reading==null) missing.add("Chưa có chỉ số công tơ hợp lệ của kỳ");
                else {
                    var start=reading.startIndex(); var end=reading.endIndex();
                    if(start!=null && start.signum()<0 || end!=null && end.signum()<0
                            || start!=null && end!=null && end.compareTo(start)<0) throw ProvisionalChargeException.invalidSource();
                    if(start==null) missing.add("Chưa có chỉ số công tơ đầu kỳ");
                    if(end==null) missing.add("Chưa có chỉ số công tơ cuối kỳ");
                    if(start!=null && end!=null) consumption=confirmedConsumption == null ? end.subtract(start) : confirmedConsumption;
                }
            }
            case QUANTITY -> { if(quantity==null) missing.add("Chưa nhập số lượng sử dụng thực tế"); }
            case CUSTOM -> { if(manual==null) missing.add("Chưa nhập khoản phí thực tế của dịch vụ"); }
            case FIXED -> { }
        }
        var context=new ChargeContext(rate.unitPrice()==null?null:BigDecimal.valueOf(rate.unitPrice()),quantity,consumption,factor,manual);
        if(!missing.isEmpty()) return new ChargeQuote(service.id().toString(),service.name(),method,service.unit(),
                context,rate,null,ItemChargeStatus.MISSING_DATA,String.join("; ",missing));
        BigDecimal value=switch(method) {
            case METERED -> consumption.multiply(context.rate());
            case FIXED -> context.rate();
            case QUANTITY -> quantity.multiply(context.rate());
            case CUSTOM -> BigDecimal.valueOf(manual);
        };
        if (method == ChargeMethod.FIXED || method == ChargeMethod.QUANTITY) {
            if (billableServiceDays == null) value = value.multiply(factor);
            else if (Boolean.TRUE.equals(rate.prorate()))
                value = value.multiply(BigDecimal.valueOf(billableServiceDays)).divide(BigDecimal.valueOf(cycleDays), 0, RoundingMode.HALF_UP);
        }
        try {
            return new ChargeQuote(service.id().toString(),service.name(),method,service.unit(),context,rate,
                    value.setScale(0,RoundingMode.HALF_UP).longValueExact(),ItemChargeStatus.CALCULATED,null);
        } catch(ArithmeticException e) { throw ProvisionalChargeException.invalidSource(); }
    }
    public BigDecimal segmentConsumption(Period period, Reading reading, List<Segment> segments) {
        if (segments.isEmpty()) return null;
        if (reading == null || !period.id().equals(reading.periodId())) throw ProvisionalChargeException.invalidSource();
        var ordered = segments.stream().sorted(Comparator.comparing(Segment::fromAt)).toList();
        var next = period.fromDate().atStartOfDay(ProvisionalAccess.ZONE).toInstant();
        var periodEnd = period.toDate().atStartOfDay(ProvisionalAccess.ZONE).toInstant();
        BigDecimal consumption = BigDecimal.ZERO;
        for (int index = 0; index < ordered.size(); index++) {
            var segment = ordered.get(index);
            boolean initial = index == 0;
            if (!reading.id().equals(segment.readingId()) || !next.equals(segment.fromAt())
                || !segment.fromAt().isBefore(segment.toAt()) || segment.toAt().isAfter(periodEnd)
                || segment.startIndex().signum() < 0 || segment.endIndex().compareTo(segment.startIndex()) < 0
                || segment.confirmedBy() == null || segment.confirmedAt() == null
                || (initial ? !"INITIAL".equals(segment.event()) || segment.startIndex().compareTo(reading.startIndex()) != 0
                    || segment.endIndex().compareTo(reading.endIndex()) != 0
                    : !Set.of("RESET","REPLACEMENT").contains(segment.event()) || segment.reason() == null || segment.reason().isBlank()))
                throw ProvisionalChargeException.invalidSource();
            consumption = consumption.add(segment.endIndex().subtract(segment.startIndex()));
            next = segment.toAt();
        }
        if (!periodEnd.equals(next)) throw ProvisionalChargeException.invalidSource();
        return consumption;
    }

    public ChargeQuote quoteAdjustment(Adjustment adjustment) {
        if(adjustment.amount()==null || adjustment.amount()<0 || adjustment.description()==null
                || adjustment.description().isBlank() || !Set.of("FEE","DISCOUNT").contains(adjustment.type()))
            throw ProvisionalChargeException.invalidSource();
        long amount=adjustment.type().equals("DISCOUNT")?-adjustment.amount():adjustment.amount();
        return new ChargeQuote(adjustment.id().toString(),adjustment.description(),ChargeMethod.CUSTOM,"lần",
                new ChargeContext(null,null,null,BigDecimal.ONE,adjustment.amount()),null,amount,ItemChargeStatus.CALCULATED,null);
    }
    public void validateDuplicateSources(Collection<String> recordedCustomNames, List<Adjustment> adjustments) {
        var names=new HashSet<String>();
        recordedCustomNames.forEach(n->names.add(n.trim().toLowerCase(Locale.ROOT)));
        if(adjustments.stream().anyMatch(a->"FEE".equals(a.type()) && a.description()!=null
                && names.contains(a.description().trim().toLowerCase(Locale.ROOT)))) throw ProvisionalChargeException.invalidSource();
    }
    public ProvisionalPeriodSummary summarize(List<ChargeQuote> quotes) {
        int calculated=0,missing=0; BigInteger sum=BigInteger.ZERO;
        long total;
        try {
            for(var q:quotes) {
                if(q.status()==ItemChargeStatus.CALCULATED) {
                    if(q.amount()==null) throw ProvisionalChargeException.invalidSource();
                    sum=sum.add(BigInteger.valueOf(q.amount())); calculated++;
                } else if(q.status()==ItemChargeStatus.MISSING_DATA && q.amount()==null) missing++;
                else throw ProvisionalChargeException.invalidSource();
            }
            total=sum.longValueExact();
        } catch(ArithmeticException e) { throw ProvisionalChargeException.invalidSource(); }
        var status=quotes.isEmpty()?ProvisionalSummaryStatus.EMPTY:missing==0?ProvisionalSummaryStatus.FULL:
                calculated==0?ProvisionalSummaryStatus.INSUFFICIENT_DATA:ProvisionalSummaryStatus.PARTIAL;
        String label=switch(status) {
            case EMPTY -> "Không có khoản dịch vụ/phí trong kỳ đã chọn";
            case FULL -> "Tổng tạm tính";
            case PARTIAL -> "Tổng một phần (Tạm tính chưa đầy đủ)";
            case INSUFFICIENT_DATA -> "Chưa đủ dữ liệu để tạm tính";
        };
        return new ProvisionalPeriodSummary(status,status==ProvisionalSummaryStatus.INSUFFICIENT_DATA?null:total,calculated,missing,label);
    }
}
