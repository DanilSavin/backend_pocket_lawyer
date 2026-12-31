CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE gk_sections (
    snapshot date NOT NULL,
    id text NOT NULL,
    article text NOT NULL,
    heading text NOT NULL,
    body text NOT NULL,
    edition text NOT NULL,
    source_url text NOT NULL,
    model text NOT NULL,
    embedding vector(1024),
    search tsvector GENERATED ALWAYS AS (
        setweight(to_tsvector('russian', heading), 'A') ||
        setweight(to_tsvector('russian', body), 'B')
    ) STORED,
    PRIMARY KEY (snapshot, id)
);

CREATE INDEX gk_text_search ON gk_sections USING gin(search);
