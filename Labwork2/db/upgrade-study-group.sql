-- Apply to a LAB2 copy of the LAB1 database before the first LAB2 deployment.
-- Old groups remain readable. Fill in their cohort and campus when editing them.
BEGIN;
ALTER TABLE study_group ADD COLUMN IF NOT EXISTS admission_year integer;
ALTER TABLE study_group ADD COLUMN IF NOT EXISTS campus_code varchar(24);
ALTER TABLE study_group ADD COLUMN IF NOT EXISTS row_version bigint;
UPDATE study_group SET row_version = 1 WHERE row_version IS NULL;
COMMIT;
