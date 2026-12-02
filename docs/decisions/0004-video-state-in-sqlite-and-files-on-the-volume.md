---
title: Keep the video state in the SQLite file mbve.db and the video files on the workspace volume
type: decision
status: current
updated: 2026-12-02
sources:
  - src/main/java/io/github/mbero/mbve/domain/port/out/VideoStore.java
  - src/main/java/io/github/mbero/mbve/adapter/out/persistence/SqliteVideoStore.java
  - src/main/resources/db/videos.sql
tags: [video]
---

# 0004 — Keep the video state in the SQLite file mbve.db and the video files on the workspace volume

| Field | Value |
|---|---|
| Status | accepted |
| Date | 2026-12-02 |
| Deciders | Project owner (decision D4 of 2026-11-30, retention decided 2026-12-02) |
| Supersedes | none |
| Superseded by | none |

## Context

A video job runs for minutes, passes several states and must survive a restart of the service. A video file is large: a few megabytes per minute. The owner runs one small host.

## Decision

The video state is one row per note and `video.revision` in the table `videos` of the SQLite file `mbve.db`, behind the outbound port `VideoStore` (`SqliteVideoStore`, plain JDBC). A row holds the note path, the revision, the state, the storyboard JSON, the reason and the times. Files of a video live under `<workspace>/videos/<id>/`. The service keeps the files of the **20 newest videos** (a setting, default 20); it deletes older files and keeps their rows. MP4 files never go into the Pages repository.

## Alternatives considered

| Option | Why we rejected it |
|---|---|
| A second table in the mb2e history file | Two services would write one file |
| No retention limit | The volume of a small host fills up |
| Delete the row when a note is withdrawn | The service would forget a video that is already on YouTube |

## Consequences

**Positive:**

- One file holds the state; the backup of the volume covers it.
- A restart continues from the stored state.

**Negative — the cost we accept:**

- A deleted video file cannot be shown again without a new render.

## Revisit when

The videos need more than one host, or the owner wants a different limit.
