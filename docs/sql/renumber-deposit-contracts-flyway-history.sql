-- One-time metadata alignment for the two already-applied V11 migrations.
-- Pair with V11_1__deposit_contracts.sql; see ../flyway-version-collision.md.
-- The DO statement is atomic, including when run without an explicit transaction.
DO $$
BEGIN
    LOCK TABLE flyway_schema_history IN SHARE ROW EXCLUSIVE MODE;

    IF (SELECT count(*) FROM flyway_schema_history
        WHERE version = '11' AND type = 'JDBC'
          AND script = 'db.migration.V11__customer_vehicle_management'
          AND description = 'customer vehicle management' AND checksum IS NULL AND success) <> 1
       OR (SELECT count(*) FROM flyway_schema_history WHERE version = '11' AND type = 'JDBC') <> 1
       OR EXISTS (SELECT 1 FROM flyway_schema_history
                  WHERE version = '11' AND type <> 'JDBC'
                    AND NOT (type = 'SQL' AND script = 'V11__deposit_contracts.sql')) THEN
        RAISE EXCEPTION 'Unexpected V11 history; inspect the database before renumbering';
    END IF;

    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '11.1') THEN
        IF (SELECT count(*) FROM flyway_schema_history WHERE version = '11.1') = 1
           AND EXISTS (SELECT 1 FROM flyway_schema_history
                       WHERE version = '11.1' AND type = 'SQL'
                         AND script = 'V11_1__deposit_contracts.sql'
                         AND description = 'deposit contracts' AND checksum = -1352188603 AND success)
           AND NOT EXISTS (SELECT 1 FROM flyway_schema_history
                           WHERE script = 'V11__deposit_contracts.sql') THEN
            RETURN;
        END IF;
        RAISE EXCEPTION 'Version 11.1 is already occupied or renumbering is incomplete';
    END IF;

    IF (SELECT count(*) FROM flyway_schema_history
        WHERE version = '11' AND type = 'SQL' AND script = 'V11__deposit_contracts.sql'
          AND description = 'deposit contracts' AND checksum = -1352188603 AND success) <> 1 THEN
        RAISE EXCEPTION 'Expected the successfully applied, unchanged deposit-contracts SQL V11';
    END IF;

    UPDATE flyway_schema_history
       SET version = '11.1', script = 'V11_1__deposit_contracts.sql'
     WHERE version = '11' AND type = 'SQL' AND script = 'V11__deposit_contracts.sql'
       AND description = 'deposit contracts' AND checksum = -1352188603 AND success;
END $$;
