-- Auto-drafts create billing periods outside PeriodRegistrationService.
-- Use the same cycle anchor as invoice pricing, including mid-cycle applications.
CREATE FUNCTION ensure_draft_meter_requirements(target_period uuid) RETURNS integer
LANGUAGE plpgsql AS $$
DECLARE
    inserted_count integer;
BEGIN
    PERFORM 1 FROM room_tenancies t JOIN billing_periods p ON p.tenancy_id = t.id
        WHERE p.id = target_period FOR UPDATE OF t;

    WITH candidates AS (
        SELECT p.id, p.tenancy_id, p.from_date, p.to_date, cfg.id AS config_id,
               s.id AS service_id, s.name, s.unit,
               greatest(p.cycle_start::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh', cfg.applied_at) AS basis
        FROM billing_periods p
        JOIN room_tenancies t ON t.id = p.tenancy_id
        JOIN contracts c ON c.id = t.rental_contract_id
        JOIN room_service_configs cfg ON cfg.room_id = t.room_id
        JOIN catalog_services s ON s.id = cfg.service_id AND s.host_id = c.host_id
        WHERE p.id = target_period AND p.status = 'OPEN' AND s.method = 'METERED'
          AND NOT EXISTS (SELECT FROM invoices i WHERE i.period_id = p.id AND i.lifecycle <> 'DRAFT')
    ), inserted AS (
        INSERT INTO period_meter_requirements
            (id, period_id, room_service_id, previous_requirement_id, initial_period, basis_at,
             room_revision_id, service_name, unit, method, version)
        SELECT gen_random_uuid(), x.id, x.config_id, prev.id, prev.id IS NULL, x.basis,
               rev.id, x.name, x.unit, 'METERED', 0
        FROM candidates x
        JOIN service_price_revisions rev ON rev.room_service_config_id = x.config_id
            AND rev.enabled AND rev.effective_from <= x.basis
            AND (rev.effective_to IS NULL OR x.basis < rev.effective_to)
        LEFT JOIN LATERAL (
            SELECT m.id FROM period_meter_requirements m JOIN billing_periods b ON b.id = m.period_id
            WHERE b.tenancy_id = x.tenancy_id AND m.room_service_id = x.config_id
              AND b.to_date <= x.from_date ORDER BY b.to_date DESC LIMIT 1
        ) prev ON true
        WHERE x.basis < (x.to_date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh')
          -- Never splice a new baseline into an already registered chain.
          AND NOT EXISTS (
              SELECT FROM period_meter_requirements m JOIN billing_periods b ON b.id = m.period_id
              WHERE b.tenancy_id = x.tenancy_id AND m.room_service_id = x.config_id
                AND b.from_date >= x.to_date)
        ON CONFLICT (period_id, room_service_id) DO NOTHING
        RETURNING room_service_id
    ), locked AS (
        UPDATE catalog_services s SET method_locked_at = greatest(s.updated_at, now()),
            updated_at = greatest(s.updated_at, now()), version = s.version + 1,
            mutation_counter = s.mutation_counter + 1
        FROM candidates x JOIN inserted i ON i.room_service_id = x.config_id
        WHERE s.id = x.service_id AND s.method_locked_at IS NULL
    )
    SELECT count(*) INTO inserted_count FROM inserted;
    RETURN inserted_count;
END;
$$;

DO $$
DECLARE draft_id uuid;
BEGIN
    FOR draft_id IN
        SELECT p.id FROM billing_periods p JOIN invoices i ON i.period_id = p.id
        WHERE p.status = 'OPEN' AND i.lifecycle = 'DRAFT'
        ORDER BY p.tenancy_id, p.from_date
    LOOP
        PERFORM ensure_draft_meter_requirements(draft_id);
    END LOOP;
END;
$$;
