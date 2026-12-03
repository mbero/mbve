---
title: Session history
type: context
status: current
updated: 2026-12-02
sources: []
tags: [meta, sessions]
---

# Session history

Append-only log of agent sessions. It carries the context that a reset would
destroy: decisions, dead ends, and open questions.

**Read this file at the start of every session.**
**Append to it before every session ends.**

Procedure: [`.agents/procedures/session-handoff.md`](../../.agents/procedures/session-handoff.md).

## Rules

1. **Append. Never rewrite an earlier entry.**
2. **Record the dead ends.**
3. **Name files, not feelings.**
4. **An open question must name who or what can answer it.**
5. Keep the newest entry at the top.
6. **Keep ten entries here.** Older entries move to `archive/YYYY.md`.

---

## 2026-12-03 — Session 2: the listener, the CLI and the allow-list (P2 S05–S07)

- **Done:** `SnapshotListener` (one transacted JMS session, malformed refused once, failed run at most 5 deliveries, broker retry every 5 s); `mbve storyboard <note.md> [--json]` through `DraftService` and the shared `ScriptStep`; `MbveEnvironment` (`MBVE_*`, `_FILE` twins) and `Settings` with hidden secrets; `StepLog` (`step=start|broker|video|storyboard`); `ServerModeEndToEndTest` on PostgreSQL, an embedded broker and a local Claude stand-in.
- **Found by the end-to-end test:** mb2e sends `"voice": null` for a note without a voice, and the column `voice` is `NOT NULL`; `Video.detected` now stores a missing setting as an empty text.
- **Dead end:** the embedded broker fails on Java 25 with `getSubject is not supported` while its audit log is on; `src/test/resources/logback-test.xml` switches `org.apache.activemq.audit` off.
- **Choices:** the CLI starts no Spring context; the server has no web server yet (the listener thread keeps the process alive); the note limit default stays 60000 as in ADR 0005.
- **Open:** container image and compose for mbve (owner: which host compose); health endpoint (P5); default `video.length` (owner).

## 2026-12-02 — Session 1: the repository starts from the mb2e video branch

- **Goal:** move the video work out of mb2e into this repository (owner, 2026-12-02).
- **Done:** the knowledge-base skeleton, `LICENSE` (all rights reserved), the logo, the Maven build; the storyboard code of the mb2e branch `feature/video-ready` (never pushed) imported under `io.github.mbero.mbve`; `StoryboardService` now takes a `VideoSnapshot` instead of reading the vault; ADRs 0002–0007.
- **Issues:** mb2e #11 and #13–#17 were transferred here as #1–#6; P0 is #7; the sender in mb2e is mbero/mb2e#19.
- **Decisions:** ActiveMQ Artemis; one snapshot per deployment; CLI `mbve storyboard <note.md>`; `GET /api/videos` comes with P5; shared code is copied.
- **Later the same day:** the owner chose PostgreSQL to practise a production stack (ADR 0008): one instance for mb2e and mbve, one schema and role each, Flyway, Testcontainers. `SqliteVideoStore` became `PostgresVideoStore`. Testcontainers needs `DOCKER_HOST` with Rancher Desktop.
- **Open:** default `video.length` = `short` (owner); where the broker runs on the host (owner); how the YouTube id reaches mb2e in P6 (owner).
