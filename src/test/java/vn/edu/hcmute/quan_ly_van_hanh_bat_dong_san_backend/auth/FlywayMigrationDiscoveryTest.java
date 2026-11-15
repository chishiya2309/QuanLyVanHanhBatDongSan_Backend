package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FlywayMigrationDiscoveryTest {
    @Test
    void discoversSqlAndJavaMigrationsWithUniqueVersions() {
        // Resolve the real runtime classpath, without executing PostgreSQL SQL on H2.
        var migrations = Flyway.configure()
                .dataSource("jdbc:h2:mem:flyway-discovery-" + UUID.randomUUID(), "sa", "")
                .load().info().all();

        var expected = new ArrayList<>(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "11.1", "12", "13", "14", "15", "16", "17"));
        // V18 belongs to the colleague's room-handover module. Its original SQL
        // has not been shared in this branch; only that exact migration may use 18.
        // Flyway still rejects a shared database's missing V18 at startup.
        Arrays.stream(migrations).filter(m -> "18".equals(m.getVersion().toString())).findFirst().ifPresent(m -> {
            assertEquals("V18__room_tenancy_handover.sql", m.getScript());
            assertEquals(-1976289853, m.getChecksum());
            expected.add("18");
        });
        expected.add("19");
        assertEquals(expected,
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "11.1", "12", "13", "14"),
                Arrays.stream(migrations).map(migration -> migration.getVersion().toString()).toList());
        assertEquals("JDBC", migrations[10].getType().name());
        assertEquals("db.migration.V11__customer_vehicle_management", migrations[10].getScript());
        assertEquals("SQL", migrations[11].getType().name());
        assertEquals("V11_1__deposit_contracts.sql", migrations[11].getScript());
        // V14 already exists in the shared database for UC29; UC36 must never claim it.
        assertEquals("V14__rental_contract_amendments.sql", migrations[14].getScript());
        assertEquals(2066763689, migrations[14].getChecksum());
        assertEquals("V15__room_service_configuration.sql", migrations[15].getScript());
        assertEquals(1006642772, migrations[15].getChecksum());
        assertEquals("V16__period_meter_readings.sql", migrations[16].getScript());
        assertEquals("V17__service_usages_and_period_adjustments.sql", migrations[17].getScript());
        var funding = Arrays.stream(migrations).filter(m -> "19".equals(m.getVersion().toString())).findFirst().orElseThrow();
        assertEquals("V19__funding_sources.sql", funding.getScript());
        assertEquals(595878392, funding.getChecksum());
    }
}
