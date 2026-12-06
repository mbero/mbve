---
title: Domain rules
type: context
status: draft
updated: 2026-12-06
sources:
  - src/main/java/io/github/mbero/mbve/domain/service/StoryboardService.java
  - src/main/java/io/github/mbero/mbve/domain/service/StoryboardValidator.java
  - src/main/java/io/github/mbero/mbve/domain/model/Video.java
tags: [domain]
---

# Domain — mbve

## Actors

| Actor | Role |
|---|---|
| Owner | Writes the notes, marks a note for a video, approves a storyboard (P5), publishes on YouTube by hand |
| mb2e | Selects the candidates and sends the snapshot (mbero/mb2e#12, mbero/mb2e#19) |
| Claude API | Writes the storyboard from the note text |

## Video states

`detected → script_ready`; side states `refused`, `failed`, `withdrawn`. `approved` exists as a name: a stored video renders only in that state. Later phases add the approval itself, `narrated`, `rendered`, `uploaded`, `published` (mbero/mbve#1, D9).

## Business rules

| ID | Rule | Status | Evidence | Confirmed by |
|---|---|---|---|---|
| BR-001 | mbve gets note text only from an mb2e snapshot or a local file; it never reads the vault. | confirmed | ADR 0003 | owner, 2026-12-02 |
| BR-002 | A video is one row per note and `video.revision`; a stored revision is skipped. | confirmed | `StoryboardService.java`, ADR 0004 | owner, 2026-11-30 |
| BR-003 | `failed` and `detected` rows are written again on the next run; a `refused` row is tried again only for a new `video.revision`. | inferred | `StoryboardService.java` | |
| BR-004 | A note missing from a snapshot becomes `withdrawn` with the reason of mb2e, or "the note is gone or no longer carries the tag"; its row and storyboard stay. | confirmed | `StoryboardService.java`, ADR 0004 | owner, 2026-12-02 |
| BR-005 | A withdrawn video with a storyboard returns to `script_ready` without a new call when its note qualifies again. | inferred | `StoryboardService.java` | |
| BR-006 | A note without text, or with more characters than the limit (default 60000), is refused before any call. | confirmed | `StoryboardService.java`, ADR 0005 | owner, 2026-12-02 |
| BR-007 | A storyboard is valid only with scenes from the closed catalog and within the field limits; otherwise the video is `refused` with the reason. | confirmed | `StoryboardValidator.java`, ADR 0005 | owner, 2026-11-30 |
| BR-008 | An unset `video.length` means `short` (1–4 scenes, at most 1200 narration characters); `standard` is 3–12 scenes and at most 6000. | inferred | `StoryboardValidator.java` | open: the owner has not confirmed the default |
| BR-009 | A snapshot of another schema version starts no work. | inferred | `StoryboardService.java` | |
| BR-011 | A malformed snapshot message is refused once and never run; a run that fails is delivered again at most 5 times, then dropped. | inferred | `SnapshotListener.java` | |
| BR-012 | The CLI writes the storyboard of a local note with the same limits and validation as the server and stores nothing; the tags of the note do not count. | confirmed | `DraftService.java` | owner, 2026-12-02 (D11) |
| BR-010 | The files of the 20 newest videos stay; older files are deleted, their rows stay. | confirmed | `PostgresVideoStore.java`, ADR 0008 | owner, 2026-12-02 |
