ALTER TABLE employees
    ADD COLUMN IF NOT EXISTS photo_media_path VARCHAR(500);

ALTER TABLE attendance_punches
    ADD COLUMN IF NOT EXISTS snapshot_media_path VARCHAR(500);
