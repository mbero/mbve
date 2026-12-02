-- The video state of the server mode: one row per note and video.revision. Times are ISO-8601 instants in UTC.
CREATE TABLE IF NOT EXISTS videos (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    note        TEXT    NOT NULL,
    revision    INTEGER NOT NULL,
    state       TEXT    NOT NULL,
    lang        TEXT    NOT NULL,
    length      TEXT    NOT NULL,
    voice       TEXT    NOT NULL,
    storyboard  TEXT,
    reason      TEXT,
    detected_at TEXT    NOT NULL,
    updated_at  TEXT    NOT NULL,
    UNIQUE (note, revision)
);
