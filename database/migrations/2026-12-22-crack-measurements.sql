-- Crack measurements on complaints and returns.
--
-- The browser already measures every photo (Baseline 1 from the CSE281 project).
-- These columns keep those numbers so staff can sort, filter and report on them
-- instead of reading them out of a text description.
--
-- The application also adds these columns at start-up (CrackMeasureSchema), so
-- running this file is only needed for a fresh install or a manual migration.

ALTER TABLE maintenance_requests
    ADD COLUMN crack_percent          DECIMAL(5,2) NULL,
    ADD COLUMN crack_regions          INT          NULL,
    ADD COLUMN crack_largest_area_pct DECIMAL(5,2) NULL,
    ADD COLUMN crack_photos           INT          NULL,
    ADD COLUMN analysis_width         INT          NULL,
    ADD COLUMN crack_method           VARCHAR(40)  NULL,
    ADD INDEX idx_maint_crack_percent (crack_percent);

ALTER TABLE returns
    ADD COLUMN crack_percent DECIMAL(5,2) NULL,
    ADD COLUMN crack_regions INT          NULL,
    ADD COLUMN crack_photos  INT          NULL;
