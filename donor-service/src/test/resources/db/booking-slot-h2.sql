-- H2 lacks PostgreSQL partial expression indexes. NULL keys allow cancelled rows.
ALTER TABLE appointments ADD COLUMN booked_bank_key VARCHAR(255) GENERATED ALWAYS AS
    (CASE WHEN status = 'BOOKED' THEN LOWER(TRIM(bank_name)) END);
CREATE UNIQUE INDEX bloodlink_booked_slot_uq ON appointments (booked_bank_key, scheduled_at);
