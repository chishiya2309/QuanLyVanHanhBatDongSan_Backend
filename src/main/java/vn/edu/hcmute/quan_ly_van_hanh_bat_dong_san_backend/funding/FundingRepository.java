package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Repository;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding.FundingDtos.*;

@Repository @RequiredArgsConstructor
public class FundingRepository {
    private final JdbcTemplate jdbc;
    private static final String SELECT="""
        select s.*, (exists(select 1 from payments p where p.source_id=s.id)
            or exists(select 1 from cash_entries c where c.source_id=s.id)
            or exists(select 1 from bank_transfers b where b.source_id=s.id)) as has_transactions
        from funding_sources s
        """;
    public record State(Source source,long policyVersion) {}
    private static final RowMapper<State> MAPPER=(r,n)-> {
        var type=FundingType.valueOf(r.getString("type")); boolean used=r.getBoolean("has_transactions");
        var details=type==FundingType.BANK?new Details(r.getString("bank_code"),r.getString("account_number"),r.getString("account_holder")):null;
        return new State(new Source(r.getObject("id",UUID.class),r.getString("name"),type,details,r.getBoolean("active"),
                used,r.getLong("version"),type==FundingType.BANK&&!used),r.getLong("policy_version"));
    };
    public List<Source> list(UUID host,FundingType type,Boolean active) {
        String sql=SELECT+" where s.host_id=?"; var args=new ArrayList<Object>(); args.add(host);
        if(type!=null) {sql+=" and s.type=?"; args.add(type.name());}
        if(active!=null) {sql+=" and s.active=?"; args.add(active);}
        return jdbc.query(sql+" order by s.name_key,s.id",MAPPER,args.toArray()).stream().map(State::source).toList();
    }
    public Optional<State> find(UUID host,UUID id,boolean lock) {
        // Separate lock and projection: after waiting, READ COMMITTED sees the committed first transaction.
        if(lock && jdbc.queryForList("select id from funding_sources where id=? and host_id=? for update",id,host).isEmpty()) return Optional.empty();
        return jdbc.query(SELECT+" where s.id=? and s.host_id=?",MAPPER,id,host).stream().findFirst();
    }
    public boolean belongsToAnotherHost(UUID id,UUID host) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from funding_sources where id=? and host_id<>?)",Boolean.class,id,host));
    }
    public List<Bank> banks() { return jdbc.query("select bank_code,name from supported_banks order by bank_code",(r,n)->new Bank(r.getString(1),r.getString(2))); }
    public boolean bankExists(String code) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from supported_banks where bank_code=?)",Boolean.class,code));
    }
    public void insert(UUID id,UUID host,FundingRequests.Create c) {
        var b=c.bankDetails();
        jdbc.update("""
            insert into funding_sources(id,host_id,name,name_key,type,bank_code,account_number,account_holder,active,version,policy_version,history_locked)
            values(?,?,?,lower(?),?,?,?,?,true,0,0,false)
            """,id,host,c.name(),c.name(),c.type().name(),b==null?null:b.bankCode(),b==null?null:b.accountNumber(),b==null?null:b.accountHolder());
    }
    public void update(UUID host,Source old,String name,Details b) {
        int count=jdbc.update("""
            update funding_sources set name=?,name_key=lower(?),bank_code=?,account_number=?,account_holder=?,version=version+1
            where id=? and host_id=? and version=?
            """,name,name,b==null?null:b.bankCode(),b==null?null:b.accountNumber(),b==null?null:b.accountHolder(),old.id(),host,old.version());
        if(count!=1) throw FundingFailure.stale();
    }
    public void status(UUID host,Source old,boolean active) {
        if(jdbc.update("update funding_sources set active=?,version=version+1 where id=? and host_id=? and version=?",
                active,old.id(),host,old.version())!=1) throw FundingFailure.stale();
    }
    public List<AffectedRoom> affected(UUID host,UUID source) {
        return jdbc.query("""
            select r.id,r.code,r.name,b.name as building_name,
              case when p.cash_default_id=? then 'CASH' else 'BANK' end as default_role
            from room_payment_policies p join rooms r on r.id=p.room_id
            join floors f on f.id=r.floor_id join buildings b on b.id=f.building_id join areas a on a.id=b.area_id
            where p.host_id=? and a.host_id=? and (p.cash_default_id=? or p.bank_default_id=?) order by r.id
            """,(r,n)->new AffectedRoom(r.getObject("id",UUID.class),r.getString("code"),r.getString("name"),
                r.getString("building_name"),r.getString("default_role")),source,host,host,source,source);
    }
}
