-- UC64/UC65: Allow Host-targeted notification receipts where customer_id is NULL and account_id is the Host's account.
ALTER TABLE notification_receipts
    ALTER COLUMN customer_id DROP NOT NULL;
