-- Incident recovery for an already-applied UC21 Java migration whose history row
-- is missing. Run in ONE transaction (for example, psql -1 -v ON_ERROR_STOP=1).
-- This does not execute V11 or change Customer/Vehicle data or schema.
-- See docs/flyway-history-recovery.md before using it on another database.
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '30s';
LOCK TABLE flyway_schema_history IN SHARE ROW EXCLUSIVE MODE;
LOCK TABLE customers, vehicles IN SHARE MODE;

DO $recovery$
DECLARE
    expected_table text;
    actual_table text;
BEGIN
    IF EXISTS (
        SELECT 1 FROM flyway_schema_history
        WHERE version = '11' AND type = 'JDBC'
    ) THEN
        IF (SELECT count(*) FROM flyway_schema_history
            WHERE version = '11' AND type = 'JDBC') <> 1
           OR NOT EXISTS (
               SELECT 1 FROM flyway_schema_history
               WHERE version = '11' AND type = 'JDBC' AND success
                 AND description = 'customer vehicle management'
                 AND script = 'db.migration.V11__customer_vehicle_management'
                 AND checksum IS NULL
           ) THEN
            RAISE EXCEPTION 'UC21 history exists but does not match the Java migration; investigate manually';
        END IF;
        RAISE NOTICE 'UC21 Java migration history already exists; nothing changed';
        RETURN;
    END IF;

    -- Restrict this repair to the observed missing-rank incident. Never replace
    -- another migration or renumber any existing history entry.
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE installed_rank = 11)
       OR (SELECT count(*) FROM flyway_schema_history
           WHERE success AND type = 'SQL' AND (
               (installed_rank = 12 AND version = '11' AND script = 'V11__deposit_contracts.sql')
               OR (installed_rank = 13 AND version = '12' AND script = 'V12__add_cancellation_fields_to_deposit_contracts.sql')
               OR (installed_rank = 14 AND version = '13' AND script = 'V13__rental_contracts_and_room_tenancy.sql')
           )) <> 3 THEN
        RAISE EXCEPTION 'History does not match the missing UC21 rank-11 incident; recovery refused';
    END IF;

    IF (SELECT count(*) FROM information_schema.columns
        WHERE table_schema = current_schema() AND table_name IN ('customers', 'vehicles')
          AND column_name = 'version' AND data_type = 'bigint'
          AND is_nullable = 'NO' AND column_default IN ('0', '0::bigint')) <> 2 THEN
        RAISE EXCEPTION 'UC21 version columns are absent or incompatible; recovery refused';
    END IF;

    -- Ask this PostgreSQL server to canonicalize the expected CHECK definitions,
    -- so a same-named but weaker constraint cannot pass the verification.
    CREATE TEMP TABLE uc21_expected_customers (LIKE customers) ON COMMIT DROP;
    ALTER TABLE uc21_expected_customers
        ADD CONSTRAINT ck_customers_version CHECK (version >= 0),
        ADD CONSTRAINT ck_customers_name CHECK (full_name !~ '^[[:space:]]*$'),
        ADD CONSTRAINT ck_customers_identity_type CHECK (identity_type IN ('CCCD','PASSPORT')),
        ADD CONSTRAINT ck_customers_identity_pair CHECK (
            (identity_type IS NULL AND identity_no IS NULL)
            OR (identity_type IS NOT NULL AND identity_no IS NOT NULL AND identity_no !~ '^[[:space:]]*$'));
    CREATE TEMP TABLE uc21_expected_vehicles (LIKE vehicles) ON COMMIT DROP;
    ALTER TABLE uc21_expected_vehicles
        ADD CONSTRAINT ck_vehicles_version CHECK (version >= 0),
        ADD CONSTRAINT ck_vehicles_type CHECK (type IN ('MOTORBIKE','CAR','BICYCLE','OTHER')),
        ADD CONSTRAINT ck_vehicles_plate CHECK (plate_number !~ '^[[:space:]]*$');

    FOREACH actual_table IN ARRAY ARRAY['customers', 'vehicles'] LOOP
        expected_table := 'uc21_expected_' || actual_table;
        IF EXISTS (
            SELECT 1 FROM pg_constraint expected
            LEFT JOIN pg_constraint actual
              ON actual.conrelid = actual_table::regclass AND actual.conname = expected.conname
            WHERE expected.conrelid = expected_table::regclass AND expected.contype = 'c'
              AND (actual.oid IS NULL OR NOT actual.convalidated
                   OR pg_get_constraintdef(actual.oid) <> pg_get_constraintdef(expected.oid))
        ) THEN
            RAISE EXCEPTION 'UC21 CHECK constraints on % are absent or incompatible; recovery refused', actual_table;
        END IF;
    END LOOP;

    IF NOT EXISTS (
        SELECT 1 FROM pg_index i
        JOIN pg_class idx ON idx.oid = i.indexrelid
        JOIN pg_am am ON am.oid = idx.relam
        WHERE i.indexrelid = to_regclass('ix_customers_host_name')
          AND i.indrelid = 'customers'::regclass AND am.amname = 'btree'
          AND i.indisvalid AND i.indisready AND NOT i.indisunique
          AND i.indnkeyatts = 3 AND i.indnatts = 3
          AND i.indpred IS NULL AND i.indexprs IS NULL
          AND i.indoption::text = '0 0 0'
          AND pg_get_indexdef(i.indexrelid, 1, true) = 'host_id'
          AND pg_get_indexdef(i.indexrelid, 2, true) = 'full_name'
          AND pg_get_indexdef(i.indexrelid, 3, true) = 'id'
    ) THEN
        RAISE EXCEPTION 'UC21 Customer index is absent or incompatible; recovery refused';
    END IF;

    INSERT INTO flyway_schema_history
        (installed_rank, version, description, type, script, checksum,
         installed_by, installed_on, execution_time, success)
    VALUES
        (11, '11', 'customer vehicle management', 'JDBC',
         'db.migration.V11__customer_vehicle_management', NULL,
         current_user, current_timestamp, 0, true);
    RAISE NOTICE 'Restored missing UC21 Java migration history at rank 11';
END
$recovery$;
