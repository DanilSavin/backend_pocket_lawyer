ALTER TABLE gk_sections ADD COLUMN revision text NOT NULL DEFAULT 'legacy';
ALTER TABLE gk_sections DROP CONSTRAINT gk_sections_pkey;
ALTER TABLE gk_sections ADD PRIMARY KEY (revision, id);
CREATE INDEX gk_vector_reuse ON gk_sections(id, model) WHERE embedding IS NOT NULL;
