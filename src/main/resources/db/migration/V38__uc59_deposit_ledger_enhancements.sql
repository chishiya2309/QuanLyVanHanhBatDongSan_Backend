-- UC59: Bổ sung liên kết hợp đồng thuê trực tiếp trên cash_entries và chuẩn hóa danh mục cọc
ALTER TABLE cash_entries
    ADD COLUMN IF NOT EXISTS rental_contract_id UUID REFERENCES rental_contracts(id);

CREATE INDEX IF NOT EXISTS ix_cash_entries_rental_contract
    ON cash_entries(host_id, rental_contract_id)
    WHERE rental_contract_id IS NOT NULL;

UPDATE cash_categories
SET active = TRUE
WHERE code IN ('DEPOSIT_RECEIPT', 'DEPOSIT_REFUND')
  AND active = FALSE;
