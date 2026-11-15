package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model.ResolvedRate;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository.ProvisionalSnapshot.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public final class ProvisionalFixtures {
    public static final UUID HOST=UUID.randomUUID(),CUSTOMER=UUID.randomUUID(),ROOM=UUID.randomUUID(),
        PERIOD=UUID.randomUUID(),TENANCY=UUID.randomUUID(),CONTRACT=UUID.randomUUID(),CONFIG=UUID.randomUUID(),
        SERVICE=UUID.randomUUID(),BUILDING_CONFIG=UUID.randomUUID();
    public static Period period() {
        return new Period(PERIOD,TENANCY,LocalDate.parse("2026-11-16"),LocalDate.parse("2026-12-01"),
                LocalDate.parse("2026-11-01"),LocalDate.parse("2026-12-01"),"OPEN",0,CONTRACT,HOST,CUSTOMER,
                HOST,HOST,ROOM,"P101",UUID.randomUUID(),"Building","ACTIVE",LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-01-01"),null,null);
    }
    public static Service service(ChargeMethod method) {
        return new Service(CONFIG,ROOM,SERVICE,HOST,"Service","unit",method,Instant.parse("2026-01-01T00:00:00Z"),BUILDING_CONFIG);
    }
    public static ResolvedRate rate(ChargeMethod method,Long price,Boolean prorate) {
        return new ResolvedRate(price,method,prorate,LocalDate.parse("2026-11-01"),List.of(),"CATALOG");
    }
    public static Revision revision(String source,Long price,Boolean prorate,boolean enabled,Instant from,Instant to) {
        return new Revision(UUID.randomUUID(),source.equals("CATALOG")?SERVICE:null,source.equals("ROOM")?CONFIG:null,
                source.equals("BUILDING")?BUILDING_CONFIG:null,from,to,price==null?null:BigDecimal.valueOf(price),prorate,enabled);
    }
    public static Usage usage(BigDecimal quantity,Long manual) { return new Usage(UUID.randomUUID(),PERIOD,CONFIG,quantity,manual); }
    public static Reading reading(String start,String end) {
        return new Reading(UUID.randomUUID(),PERIOD,CONFIG,UUID.randomUUID(),new BigDecimal(start),new BigDecimal(end));
    }
    public static Adjustment adjustment(String type,long amount) { return new Adjustment(UUID.randomUUID(),PERIOD,type,"Service",amount); }
}
