CREATE TABLE postings (
    id              uuid PRIMARY KEY,
    source          text NOT NULL,
    external_id     text NOT NULL,
    title           text NOT NULL,
    company         text NOT NULL,
    public_url      text NOT NULL,
    description     text NOT NULL,
    remote          boolean NOT NULL,
    remote_modality text,
    countries       text[] NOT NULL DEFAULT '{}',
    lang            text,
    seniority       text,
    modality        text,
    tags            text[] NOT NULL DEFAULT '{}',
    min_salary      integer,
    max_salary      integer,
    published_at    timestamptz,
    content_hash    text NOT NULL,
    ingested_at     timestamptz NOT NULL,
    updated_at      timestamptz NOT NULL,
    UNIQUE (source, external_id)
);

CREATE TABLE posting_chunks (
    id              uuid PRIMARY KEY,
    posting_id      uuid NOT NULL REFERENCES postings (id) ON DELETE CASCADE,
    chunk_index     integer NOT NULL,
    content         text NOT NULL,
    embedding_model text NOT NULL,
    embedding       vector(1024) NOT NULL,
    created_at      timestamptz NOT NULL,
    UNIQUE (posting_id, chunk_index)
);
