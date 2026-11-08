package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.ModelValues;
import java.sql.*;
import java.util.*;

/** Uses the same JVM normalization as Customer, including Locale.ROOT Unicode casing. */
public class V11__customer_vehicle_management extends BaseJavaMigration {
    private record Identity(UUID hostId, String type, String number) {}
    private record Normalized(UUID id, String number) {}

    @Override public void migrate(Context context) throws Exception {
        var connection = context.getConnection();
        var normalized = new ArrayList<Normalized>();
        var identities = new HashSet<Identity>();
        try (var statement = connection.createStatement(); var rows = statement.executeQuery(
                "select id,host_id,full_name,identity_type,identity_no from customers")) {
            while (rows.next()) {
                String name = rows.getString("full_name"), type = rows.getString("identity_type");
                String number = ModelValues.optionalText(rows.getString("identity_no"));
                if (name == null || name.isBlank()) invalid("blank Customer full_name");
                if ((type == null) != (number == null)) invalid("incomplete Customer identity pair");
                if (type != null && !Set.of("CCCD", "PASSPORT").contains(type)) invalid("unsupported Customer identity_type");
                if (number != null) {
                    number = number.toUpperCase(Locale.ROOT);
                    if (number.length() > 255) invalid("normalized identity_no exceeds 255 characters");
                    if (!identities.add(new Identity(rows.getObject("host_id", UUID.class), type, number)))
                        invalid("duplicate normalized identity within a Host; resolve legacy data before retrying");
                }
                normalized.add(new Normalized(rows.getObject("id", UUID.class), number));
            }
        }
        try (var statement = connection.createStatement(); var rows = statement.executeQuery("select type,plate_number from vehicles")) {
            while (rows.next()) {
                String type = rows.getString("type"), plate = rows.getString("plate_number");
                if (type == null || !Set.of("MOTORBIKE", "CAR", "BICYCLE", "OTHER").contains(type)) invalid("unsupported Vehicle type");
                if (plate == null || plate.isBlank()) invalid("blank Vehicle plate_number");
            }
        }
        // Validate every row before changing any; Flyway also wraps the migration in one transaction.
        try (var update = connection.prepareStatement("update customers set identity_no=? where id=?")) {
            for (var item : normalized) {
                update.setString(1, item.number()); update.setObject(2, item.id()); update.addBatch();
            }
            update.executeBatch();
        }
        try (var statement = connection.createStatement()) {
            statement.execute("""
                ALTER TABLE customers ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
                ALTER TABLE vehicles ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
                ALTER TABLE customers ADD CONSTRAINT ck_customers_version CHECK (version >= 0);
                ALTER TABLE vehicles ADD CONSTRAINT ck_vehicles_version CHECK (version >= 0);
                ALTER TABLE customers ADD CONSTRAINT ck_customers_name CHECK (full_name !~ '^[[:space:]]*$');
                ALTER TABLE customers ADD CONSTRAINT ck_customers_identity_type CHECK (identity_type IN ('CCCD','PASSPORT'));
                ALTER TABLE customers ADD CONSTRAINT ck_customers_identity_pair CHECK (
                    (identity_type IS NULL AND identity_no IS NULL)
                    OR (identity_type IS NOT NULL AND identity_no IS NOT NULL AND identity_no !~ '^[[:space:]]*$'));
                ALTER TABLE vehicles ADD CONSTRAINT ck_vehicles_type CHECK (type IN ('MOTORBIKE','CAR','BICYCLE','OTHER'));
                ALTER TABLE vehicles ADD CONSTRAINT ck_vehicles_plate CHECK (plate_number !~ '^[[:space:]]*$');
                CREATE INDEX ix_customers_host_name ON customers(host_id,full_name,id);
                """);
        }
    }
    private static void invalid(String reason) throws SQLException {
        throw new SQLException("UC21 migration rejected legacy data: " + reason);
    }
}
