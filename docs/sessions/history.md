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

## 2026-12-02 — Session 1: the repository starts from the mb2e video branch

- **Goal:** move the video work out of mb2e into this repository (owner, 2026-12-02).
- **Done:** the knowledge-base skeleton, `LICENSE` (all rights reserved), the logo, the Maven build; the storyboard code of the mb2e branch `feature/video-ready` (never pushed) imported under `io.github.mbero.mbve`; `StoryboardService` now takes a `VideoSnapshot` instead of reading the vault; ADRs 0002–0007.
- **Issues:** mb2e #11 and #13–#17 were transferred here as #1–#6; P0 is #7; the sender in mb2e is mbero/mb2e#19.
- **Decisions:** ActiveMQ Artemis; one snapshot per deployment; CLI `mbve storyboard <note.md>`; `GET /api/videos` comes with P5; shared code is copied.
- **Later the same day:** the owner chose PostgreSQL to practise a production stack (ADR 0008): one instance for mb2e and mbve, one schema and role each, Flyway, Testcontainers. `SqliteVideoStore` became `PostgresVideoStore`. Testcontainers needs `DOCKER_HOST` with Rancher Desktop.
- **Open:** default `video.length` = `short` (owner); where the broker runs on the host (owner); how the YouTube id reaches mb2e in P6 (owner).
