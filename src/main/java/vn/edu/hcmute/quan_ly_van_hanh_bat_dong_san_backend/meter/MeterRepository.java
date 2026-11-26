package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.math.BigDecimal;
import java.sql.*;
import java.time.*;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterDtos.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterDtos.Period;

@Repository @RequiredArgsConstructor
public class MeterRepository {
    private final JdbcTemplate jdbc;
    public record State(UUID id, Period period, UUID roomServiceId, String buildingName, String serviceName, String unit,
            UUID previousId, boolean initial, Instant basis, UUID revisionId, long requirementVersion,
            UUID readingId, BigDecimal start, BigDecimal end, String source, UUID sourceReadingId,
            UUID sourceSnapshotId, long readingVersion, String invoiceLifecycle, Long invoiceVersion, long periodVersion,
            BigDecimal segmentEnd, BigDecimal segmentConsumption) {
        BigDecimal effectiveEnd() { return segmentEnd == null ? end : segmentEnd; }
    }
    public record ConfirmedSegment(MeterRequests.Segment segment, UUID confirmedBy, Instant confirmedAt) {}
    public record Snapshot(UUID id, BigDecimal value, long reportVersion, Instant occurredAt) {}
    private static final String PERIOD_FROM="""
        from billing_periods p join room_tenancies t on t.id=p.tenancy_id join contracts c on c.id=t.rental_contract_id
        join rooms r on r.id=t.room_id join floors f on f.id=r.floor_id join buildings b on b.id=f.building_id
        join areas a on a.id=b.area_id
        """;
    public List<Period> periods(UUID host) {
        return jdbc.query("select p.*,r.id room_id,r.code room_code,b.id building_id "+PERIOD_FROM+
                " where c.host_id=? and a.host_id=? order by p.from_date,r.code,p.id", (rs,n)->period(rs),host,host);
    }
    public List<State> states(UUID host) {
        return jdbc.query("""
            select p.*,r.id room_id,r.code room_code,b.id building_id,b.name building_name,
            m.id requirement_id,m.room_service_id,m.previous_requirement_id,m.initial_period,m.basis_at,m.room_revision_id,
            m.service_name,m.unit,m.version requirement_version,
            x.id reading_id,x.start_index,x.end_index,x.source,x.source_reading_id,x.source_snapshot_id,x.version reading_version,
            i.lifecycle invoice_lifecycle,i.version invoice_version,
            (select z.end_index from meter_reading_segments z where z.reading_id=x.id
                order by z.from_at desc fetch first 1 row only) segment_end,
            (select sum(z.end_index-z.start_index) from meter_reading_segments z where z.reading_id=x.id) consumption
            """+PERIOD_FROM+"""
            join period_meter_requirements m on m.period_id=p.id
            join room_service_configs sc on sc.id=m.room_service_id and sc.room_id=r.id
            join catalog_services cs on cs.id=sc.service_id and cs.host_id=c.host_id
            left join meter_readings x on x.requirement_id=m.id
            left join invoices i on i.period_id=p.id
            where c.host_id=? and a.host_id=? order by p.from_date,r.code,m.service_name,m.id
            """, (rs,n)->new State(uuid(rs,"requirement_id"),period(rs),uuid(rs,"room_service_id"),
                rs.getString("building_name"),rs.getString("service_name"),rs.getString("unit"),uuid(rs,"previous_requirement_id"),
                rs.getBoolean("initial_period"),rs.getTimestamp("basis_at").toInstant(),uuid(rs,"room_revision_id"),
                rs.getLong("requirement_version"),uuid(rs,"reading_id"),rs.getBigDecimal("start_index"),rs.getBigDecimal("end_index"),
                rs.getString("source"),uuid(rs,"source_reading_id"),uuid(rs,"source_snapshot_id"),rs.getLong("reading_version"),
                rs.getString("invoice_lifecycle"),rs.getObject("invoice_version",Long.class),rs.getLong("version"), rs.getBigDecimal("segment_end"),
                rs.getBigDecimal("consumption")),host,host);
    }
    public List<Snapshot> snapshots(State s) {
        return jdbc.query("""
            select s.id,s.index_value,h.version,h.occurred_at from meter_snapshots s
            join handover_reports h on h.id=s.report_id where h.tenancy_id=? and s.room_service_id=?
            and h.confirmed=true and h.type='MOVE_IN' order by h.occurred_at,s.id
            """, (rs,n)->new Snapshot(uuid(rs,"id"),rs.getBigDecimal("index_value"),rs.getLong("version"),
                rs.getTimestamp("occurred_at").toInstant()),s.period.tenancyId(),s.roomServiceId);
    }
    public void checkFilters(UUID host,UUID building,List<UUID> rooms) {
        if(building!=null && jdbc.queryForObject("select count(*) from buildings b join areas a on a.id=b.area_id where b.id=? and a.host_id=?",Long.class,building,host)!=1) throw MeterFailure.missing();
        if(rooms!=null) for(var room:new HashSet<>(rooms)) {
            if(room==null || jdbc.queryForObject("select count(*) from rooms r join floors f on f.id=r.floor_id join buildings b on b.id=f.building_id join areas a on a.id=b.area_id where r.id=? and a.host_id=?",Long.class,room,host)!=1) throw MeterFailure.missing();
        }
    }
    public void lockPeriods(Collection<UUID> ids) {
        ids.stream().distinct().sorted().forEach(id->jdbc.queryForList("select id from billing_periods where id=? for update",id));
    }
    public void insert(State s,BigDecimal start,BigDecimal end,String source,UUID sourceReading,UUID snapshot,UUID account,Instant at) {
        jdbc.update("""
            insert into meter_readings(id,requirement_id,period_id,room_service_id,start_index,end_index,source,
            source_reading_id,source_snapshot_id,recorded_by,recorded_at,version) values(?,?,?,?,?,?,?,?,?,?,?,0)
            """,UUID.randomUUID(),s.id,s.period.id(),s.roomServiceId,start,end,source,sourceReading,snapshot,account,Timestamp.from(at));
    }
    public void correct(State s,BigDecimal start,BigDecimal end,UUID account,Instant at) {
        int changed=jdbc.update("update meter_readings set start_index=?,end_index=?,recorded_by=?,recorded_at=?,version=version+1 where id=? and version=?",
                start,end,account,Timestamp.from(at),s.readingId,s.readingVersion);
        if(changed!=1) throw MeterFailure.conflict("STALE_DATA","Dữ liệu đã thay đổi. Vui lòng tải lại");
    }
    public List<ConfirmedSegment> segments(UUID reading) {
        return jdbc.query("""
            select from_at,to_at,start_index,end_index,event,reason,confirmed_by,confirmed_at
            from meter_reading_segments where reading_id=?
            union all
            select p.from_date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh',
                   p.to_date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh',
                   r.start_index,r.end_index,'INITIAL',null,r.recorded_by,r.recorded_at
            from meter_readings r join billing_periods p on p.id=r.period_id
            where r.id=? and not exists (select 1 from meter_reading_segments where reading_id=r.id)
            order by from_at
            """, (rs, n) -> new ConfirmedSegment(new MeterRequests.Segment(rs.getTimestamp("from_at").toInstant(),
            rs.getTimestamp("to_at").toInstant(), rs.getBigDecimal("start_index"), rs.getBigDecimal("end_index"),
            MeterRequests.SegmentEvent.valueOf(rs.getString("event")), rs.getString("reason")),
            uuid(rs, "confirmed_by"), rs.getTimestamp("confirmed_at").toInstant()), reading, reading);
    }

    public void replaceSegments(UUID reading, List<MeterRequests.Segment> segments, UUID actor, Instant at) {
        jdbc.update("delete from meter_reading_segments where reading_id=?", reading);
        jdbc.batchUpdate("""
            insert into meter_reading_segments(reading_id,from_at,to_at,start_index,end_index,event,reason,confirmed_by,confirmed_at)
            values(?,?,?,?,?,?,?,?,?)
            """, segments, segments.size(), (statement, segment) -> {
                statement.setObject(1, reading);
                statement.setTimestamp(2, Timestamp.from(segment.fromAt()));
                statement.setTimestamp(3, Timestamp.from(segment.toAt()));
                statement.setBigDecimal(4, segment.startIndex());
                statement.setBigDecimal(5, segment.endIndex());
                statement.setString(6, segment.event().name());
                statement.setString(7, segment.reason());
                statement.setObject(8, actor);
                statement.setTimestamp(9, Timestamp.from(at));
            });
    }

    private static UUID uuid(ResultSet rs,String key)throws SQLException { return rs.getObject(key,UUID.class); }
    private static Period period(ResultSet rs)throws SQLException {
        return new Period(uuid(rs,"id"),uuid(rs,"tenancy_id"),uuid(rs,"room_id"),rs.getString("room_code"),uuid(rs,"building_id"),
                rs.getObject("from_date",LocalDate.class),rs.getObject("to_date",LocalDate.class),rs.getObject("cycle_start",LocalDate.class),
                rs.getObject("cycle_end",LocalDate.class),rs.getString("status"));
    }
}
