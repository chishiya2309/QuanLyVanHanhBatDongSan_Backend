package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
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

        var expected = List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "11.1",
                "12", "13", "14", "15", "16", "17", "18", "19", "20", "21", "22", "23", "24", "25", "26", "27", "28", "29", "30", "31", "32", "33", "34", "35", "36", "37", "38", "39", "40", "41", "42", "43", "44", "45", "46", "47", "48", "49", "50", "51", "52");
        assertEquals(expected,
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
        assertEquals("V18__room_tenancy_handover.sql", migrations[18].getScript());
        var funding = Arrays.stream(migrations).filter(m -> "19".equals(m.getVersion().toString())).findFirst().orElseThrow();
        assertEquals("V19__funding_sources.sql", funding.getScript());
        assertEquals(595878392, funding.getChecksum());
        var termination = Arrays.stream(migrations).filter(m -> "20".equals(m.getVersion().toString())).findFirst().orElseThrow();
        assertEquals("V20__termination_records.sql", termination.getScript());
        var handover = Arrays.stream(migrations).filter(m -> "21".equals(m.getVersion().toString())).findFirst().orElseThrow();
        assertEquals("V21__handover_reports_and_snapshots.sql", handover.getScript());
        assertEquals("V23__room_payment_policy_constraints.sql", migrations[23].getScript());
        assertEquals("V25__cash_invoice_payments.sql", migrations[25].getScript());
        assertEquals("SQL", migrations[26].getType().name());
        assertEquals("V26__host_expiry_threshold.sql", migrations[26].getScript());
        assertEquals("V28__automatic_payment_connections.sql", migrations[28].getScript());
        assertEquals("V29__bankhub_sandbox.sql", migrations[29].getScript());
        assertEquals("V30__invoice_drafts.sql", migrations[30].getScript());
        assertEquals("V31__billing_source_extensions.sql", migrations[31].getScript());
        assertEquals("V32__uc50_invoice_issuance_enhancements.sql", migrations[32].getScript());
        assertEquals("V33__uc52_invoice_query_audit_and_reasons.sql", migrations[33].getScript());
        assertEquals("V34__uc53_invoice_export_audit.sql", migrations[34].getScript());
        assertEquals("V45__uc90_host_billing_settings.sql", migrations[45].getScript());
        assertEquals("V46__uc92_platform_settings.sql", migrations[46].getScript());
        assertEquals("V47__uc46_payment_proof_approval.sql", migrations[47].getScript());
        assertEquals("V48__uc51_invoice_dispatch_logs.sql", migrations[48].getScript());
        assertEquals("V49__auto_draft_meter_requirements.sql", migrations[49].getScript());
        assertEquals("V50__floor_version.sql", migrations[50].getScript());
        assertEquals("V51__rental_contract_note_and_contact.sql", migrations[51].getScript());
        assertEquals("V52__allow_seal_terminated_tenancy_period.sql", migrations[52].getScript());
    }
}
