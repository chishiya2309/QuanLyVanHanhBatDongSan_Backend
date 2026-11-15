package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.springframework.jdbc.core.JdbcTemplate;
final class MeterTestCleanup {
    static void clear(JdbcTemplate jdbc) {
        String tables="meter_readings,period_meter_requirements,meter_snapshots,handover_reports,invoices,billing_periods";
        boolean postgres=jdbc.execute((java.sql.Connection c)->c.getMetaData().getDatabaseProductName().equals("PostgreSQL"));
        if(postgres) {
            jdbc.execute("TRUNCATE TABLE "+tables);
            jdbc.update("delete from contract_amendments");
        }
        else for(String table:tables.split(",")) jdbc.update("delete from "+table);
        for(String table:java.util.List.of("room_tenancies","rental_contracts","deposit_contracts","contracts"))
            jdbc.update("delete from "+table);
    }
}
