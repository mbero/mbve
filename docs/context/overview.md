---
title: Project overview
type: context
status: draft
updated: 2026-12-02
sources:
  - pom.xml
  - src/main/java/io/github/mbero/mbve/domain/service/StoryboardService.java
tags: [overview]
---

# Overview — mbve

mbve (Markdown Based Video Engine) turns a published note of the owner's knowledge base into a short narrated tutorial video: 1920×1080, 30 fps, the black-and-white MBS. look, later uploaded to YouTube as private. It is a separate service beside [mb2e](https://github.com/mbero/mb2e), which builds and deploys the site (ADR 0002).

## How a note becomes a video

| Phase | What happens | Issue | State |
|---|---|---|---|
| P1 | mb2e selects the candidates: a note with `blog-ready`, `video-ready` and valid `video.*` settings | mbero/mb2e#12 | built in mb2e |
| P1b | mb2e sends one snapshot of the candidates to an Artemis queue after each deployment | mbero/mb2e#19 | open |
| P2 | mbve asks Claude for a storyboard JSON, validates it and stores it | mbero/mbve#2 | domain, store and Claude adapter built; listener and CLI open |
| P3 | A renderer draws the scenes into a silent MP4 | mbero/mbve#3 | open |
| P4 | The owner's cloned voice narrates the scenes | mbero/mbve#4 | open |
| P5 | The owner approves a storyboard; the video goes to YouTube as private | mbero/mbve#5 | open |
| P6 | The site shows the video of a note | mbero/mbve#6 | open |

## Modes

- **CLI (local):** `mbve storyboard <note.md>` reads one note file and prints its storyboard. No broker and no database (P2).
- **Server (owner's host):** an Artemis listener takes each snapshot, writes storyboards and keeps the state in the PostgreSQL schema `mbve` (P2).

## Environments

| Environment | Where | State |
|---|---|---|
| Local | the owner's machine, `mvn -q clean verify` | in use |
| Server | the owner's small host, beside mb2e and the Artemis broker | planned |
