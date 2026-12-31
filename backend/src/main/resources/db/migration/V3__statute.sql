ALTER TABLE gk_sections ADD COLUMN statute text GENERATED ALWAYS AS (split_part(id, '-', 1)) STORED;
CREATE INDEX law_by_revision ON gk_sections(revision, statute);
