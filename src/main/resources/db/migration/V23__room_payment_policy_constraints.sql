-- Stop on invalid legacy policies. Never invent defaults or repair historical data.
DO $$
DECLARE invalid_count BIGINT;
BEGIN
    SELECT count(*) INTO invalid_count FROM room_payment_policies
    WHERE NOT (allow_cash OR allow_transfer)
       OR allow_cash <> (cash_default_id IS NOT NULL)
       OR allow_transfer <> (bank_default_id IS NOT NULL)
       OR version < 0;
    IF invalid_count > 0 THEN
        RAISE EXCEPTION 'UC42: % invalid room payment policies; correct them explicitly before retrying migration. No data was changed.', invalid_count;
    END IF;
END $$;

ALTER TABLE room_payment_policies
    DROP CONSTRAINT IF EXISTS ck_room_payment_method,
    DROP CONSTRAINT IF EXISTS ck_room_payment_cash_default,
    DROP CONSTRAINT IF EXISTS ck_room_payment_bank_default,
    DROP CONSTRAINT IF EXISTS ck_room_payment_version;

ALTER TABLE room_payment_policies
    ADD CONSTRAINT ck_room_payment_method CHECK (allow_cash OR allow_transfer),
    ADD CONSTRAINT ck_room_payment_cash_default CHECK (allow_cash = (cash_default_id IS NOT NULL)),
    ADD CONSTRAINT ck_room_payment_bank_default CHECK (allow_transfer = (bank_default_id IS NOT NULL)),
    ADD CONSTRAINT ck_room_payment_version CHECK (version >= 0);
