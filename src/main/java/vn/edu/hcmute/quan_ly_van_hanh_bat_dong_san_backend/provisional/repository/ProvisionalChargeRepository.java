package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.dto.ProvisionalPeriodHeaderDto;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.exception.ProvisionalChargeException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.LocalDate;
import java.util.*;

@Repository @RequiredArgsConstructor
public class ProvisionalChargeRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    private static final String CONTEXT = """
        from billing_periods p
        join room_tenancies t on t.id=p.tenancy_id
        join contracts c on c.id=t.rental_contract_id
        left join rental_contracts rc on rc.id=c.id
        left join customers customer on customer.id=c.customer_id
        left join rooms room on room.id=t.room_id
        left join floors f on f.id=room.floor_id
        left join buildings b on b.id=f.building_id
        left join areas a on a.id=b.area_id
        left join invoices i on i.period_id=p.id
        """;
    private static final String ACTIVE = """
        rc.status='ACTIVE' and rc.start_date<=? and t.from_date<=?
        and (t.to_date is null or ?<t.to_date)
        """;
    public boolean hasActiveTenancy(UUID host, UUID customer, LocalDate today) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
            select exists(select 1 from room_tenancies t
            join rental_contracts rc on rc.id=t.rental_contract_id
            join contracts c on c.id=rc.id
            where c.host_id=? and c.customer_id=? and
            """ + ACTIVE + ")", Boolean.class, host, customer, today, today, today));
    }
    public List<ProvisionalPeriodHeaderDto> periods(UUID host, UUID customer, LocalDate today) {
        var args=new ArrayList<Object>(); args.add(host); args.add(host);
        String scope="";
        if(customer!=null) { scope=" and c.customer_id=? and "+ACTIVE+" and p.from_date>=t.from_date"; args.add(customer); args.addAll(List.of(today,today,today)); }
        return jdbc.query("""
            select p.*, room.id room_id,room.code room_code,b.name building_name,i.lifecycle invoice_status
            """+CONTEXT+"""
            where c.host_id=? and a.host_id=? and customer.host_id=c.host_id and rc.id is not null
            and p.status='OPEN' and not exists(select 1 from invoices issued where issued.period_id=p.id and issued.lifecycle='ISSUED')
            """+scope+" order by p.from_date desc,room.code,p.id",
            (r,n)->new ProvisionalPeriodHeaderDto(r.getObject("id",UUID.class),r.getObject("room_id",UUID.class),
                r.getString("room_code"),r.getString("building_name"),r.getObject("from_date",LocalDate.class),
                r.getObject("to_date",LocalDate.class),r.getObject("cycle_start",LocalDate.class),
                r.getObject("cycle_end",LocalDate.class),r.getString("status"),r.getString("invoice_status")),args.toArray());
    }
    public record Source(ProvisionalSnapshot snapshot, String token, Map<String, String> billingVersions, BigDecimal rent) {}

    /**
     * All aggregates share a single statement's MVCC snapshot under READ_COMMITTED.
     * Raw row JSON retains versions, timestamps and inputs in the hash, including columns
     * that the calculation projection does not need. Lists have explicit stable ordering.
     */
    public Optional<Source> snapshot(UUID periodId, UUID host, UUID customer) {
        String sql="""
            with ctx as (
              select p.*,c.id contract_id,c.host_id,c.customer_id,a.host_id room_host_id,
                customer.host_id customer_host_id,room.id room_id,room.code room_code,b.id building_id,b.name building_name,
                rc.status rental_status,rc.start_date contract_start,t.from_date tenancy_from,t.to_date tenancy_to,
                t.rent, t.updated_at tenancy_updated_at,c.updated_at contract_updated_at,
                room.updated_at room_updated_at,b.updated_at building_updated_at,
                i.id invoice_id,i.lifecycle invoice_status,i.version invoice_version,i.issued_at
            """+CONTEXT+"""
              where p.id=? and c.host_id=? 
            """+(customer==null?"":" and c.customer_id=?")+"""
            ), configs as (
              select cfg.*,s.host_id,s.name,s.unit,s.method,s.version catalog_version,
                s.mutation_counter,s.updated_at catalog_updated_at,s.method_locked_at,
                bs.id building_service_config_id,bs.updated_at building_config_updated_at
              from ctx join room_service_configs cfg on cfg.room_id=ctx.room_id
              join catalog_services s on s.id=cfg.service_id
              left join building_service_configs bs on bs.building_id=ctx.building_id and bs.service_id=cfg.service_id
            ), snapshot_payload as (
            select jsonb_build_object(
              'period',(select to_jsonb(ctx) from ctx),
              'services',coalesce((select jsonb_agg(to_jsonb(cfg) order by cfg.id) from configs cfg),'[]'::jsonb),
              'revisions',coalesce((select jsonb_agg(to_jsonb(r) order by r.id) from service_price_revisions r
                where r.room_service_config_id in (select id from configs)
                or r.building_service_config_id in (select building_service_config_id from configs)
                or r.service_id in (select service_id from configs)),'[]'::jsonb),
              'requirements',coalesce((select jsonb_agg(to_jsonb(m) order by m.id) from period_meter_requirements m where m.period_id=ctx.id),'[]'::jsonb),
              'readings',coalesce((select jsonb_agg(to_jsonb(m) order by m.id) from meter_readings m where m.period_id=ctx.id),'[]'::jsonb),
              'usages',coalesce((select jsonb_agg(to_jsonb(u) order by u.id) from service_usages u where u.period_id=ctx.id),'[]'::jsonb),
              'adjustments',coalesce((select jsonb_agg(to_jsonb(d) order by d.id) from period_adjustments d where d.period_id=ctx.id),'[]'::jsonb),
              'segments',coalesce((select jsonb_agg(to_jsonb(segment) order by segment.reading_id,segment.from_at)
                from meter_reading_segments segment join meter_readings reading on reading.id=segment.reading_id
                where reading.period_id=ctx.id),'[]'::jsonb),
              'rentWaiver',(select to_jsonb(waiver) from period_rent_waiver_events waiver
                where waiver.period_id=ctx.id order by waiver.id desc limit 1)
            ) payload from ctx
            )
            select payload::text, (payload->'period'->>'rent')::numeric as rent,
                ((payload->'period') - array['invoice_id','invoice_status','invoice_version','issued_at'])::text as period,
                (payload->'services')::text as services, (payload->'revisions')::text as revisions,
                (payload->'requirements')::text as requirements, (payload->'readings')::text as readings,
                (payload->'usages')::text as usages, (payload->'adjustments')::text as adjustments,
                (payload->'segments')::text as segments, (payload->'rentWaiver')::text as waiver
            from snapshot_payload
            """;
        Object[] args=customer==null?new Object[]{periodId,host}:new Object[]{periodId,host,customer};
        return jdbc.query(sql,(r,n)-> {
            String payload=r.getString("payload");
            try {
                var versions = new TreeMap<String, String>();
                for (String key : List.of("period", "services", "revisions", "requirements", "readings", "usages", "adjustments", "segments", "waiver"))
                    versions.put(key, sha256(r.getString(key)));
                return new Source(json.readValue(payload, ProvisionalSnapshot.class), sha256(payload),
                    Collections.unmodifiableMap(versions), r.getBigDecimal("rent"));
            } catch (tools.jackson.core.JacksonException e) {
                throw new IllegalStateException("Cannot decode the billing source snapshot", e);
            }
        },args).stream().findFirst();
    }
    private static String sha256(String payload) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 unavailable",e); }
    }
}
