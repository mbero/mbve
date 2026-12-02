-- The video state: one row per note and video.revision. Flyway runs this in the schema of mbve.
CREATE TABLE videos (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    note        TEXT        NOT NULL,
    revision    INTEGER     NOT NULL CHECK (revision > 0),
    state       TEXT        NOT NULL,
    lang        TEXT        NOT NULL,
    length      TEXT        NOT NULL,
    voice       TEXT        NOT NULL,
    storyboard  JSONB,
    reason      TEXT,
    detected_at TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT videos_note_revision_unique UNIQUE (note, revision)
);

CREATE INDEX videos_updated_at_idx ON videos (updated_at DESC, id DESC);
