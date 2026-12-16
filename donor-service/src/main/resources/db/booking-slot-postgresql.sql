-- Cancelled rows remain as history and do not occupy a slot.
-- If existing BOOKED duplicates prevent index creation, stop rather than silently alter records.
CREATE UNIQUE INDEX IF NOT EXISTS bloodlink_booked_slot_uq
    ON appointments (lower(trim(bank_name)), scheduled_at) WHERE status = 'BOOKED';
