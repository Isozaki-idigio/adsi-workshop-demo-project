ALTER TABLE attendance_records DROP COLUMN memo;
ALTER TABLE attendance_records ADD COLUMN clock_in_memo VARCHAR(500);
ALTER TABLE attendance_records ADD COLUMN clock_out_memo VARCHAR(500);
