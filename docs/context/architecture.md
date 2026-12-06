---
title: Architecture
type: context
status: draft
updated: 2026-12-06
sources:
  - src/main/java/io/github/mbero/mbve/domain/service/StoryboardService.java
  - src/main/java/io/github/mbero/mbve/domain/port/out/VideoStore.java
  - src/main/java/io/github/mbero/mbve/domain/port/out/ScriptWriter.java
  - src/main/java/io/github/mbero/mbve/adapter/out/persistence/PostgresVideoStore.java
  - src/main/java/io/github/mbero/mbve/adapter/out/external/ClaudeScriptWriter.java
tags: [architecture]
---

# Architecture — mbve

Hexagonal, as in mb2e: plain-Java domain code with ports; Spring only in the adapters and the wiring.

```text
mb2e ──snapshot (JSON)──> Artemis queue ──> SnapshotListener ──> StoryboardUseCase
                                                               StoryboardService
                                                                 ├─ ScriptWriter ──> ClaudeScriptWriter ──> Claude API
                                                                 ├─ StoryboardValidator (closed scene catalog)
                                                                 └─ VideoStore ────> PostgresVideoStore ──> PostgreSQL schema mbve + <workspace>/videos/
```

## Building blocks

| Block | Role | Evidence |
|---|---|---|
| `VideoSnapshot` | The message from mb2e: candidates with text, rejected notes with reason | `domain/model/VideoSnapshot.java`, ADR 0003 |
| `StoryboardService` | One run per snapshot: withdraw, skip a stored revision, write, validate, store, prune files | `domain/service/StoryboardService.java` |
| `StoryboardValidator` | Checks the storyboard against the scene catalog and its limits | `domain/service/StoryboardValidator.java`, ADR 0005 |
| `ClaudeScriptWriter` | Asks Claude with a JSON schema output format; maps errors to `ScriptFailure` | `adapter/out/external/ClaudeScriptWriter.java` |
| `PostgresVideoStore` | Table `videos` in the schema `mbve`, files of the 20 newest videos | `adapter/out/persistence/PostgresVideoStore.java`, ADR 0008 |
| `DatabaseSchema` | Flyway migrations from `db/migration` | `adapter/out/persistence/DatabaseSchema.java`, ADR 0008 |
| `FrontMatter`, `VideoSettings` | Copied from mb2e; the CLI reads the settings of a local note | ADR 0007 |
| `SnapshotListener` | One transacted JMS session; one message is one run; malformed messages refused, failed runs at most 5 deliveries | `adapter/in/messaging/SnapshotListener.java` |
| `DraftService`, `ScriptStep` | The CLI use case and the write-and-validate step that it shares with `StoryboardService` | `domain/service/` |
| `StoryboardCommand` | `mbve storyboard <note.md> [--json]`; no broker, no database | `adapter/in/cli/StoryboardCommand.java` |
| `MbveEnvironment`, `Settings` | The `MBVE_*` allow-list; secrets hidden in every text form | `MbveEnvironment.java`, ADR 0006 |
| `StepLog` | One `step=` line per event on the logger `mbve.step` | `adapter/in/log/StepLog.java` |
| `RenderService` | Checks the renderer before any paid call, then renders a note, a storyboard file, or an approved video | `domain/service/RenderService.java` |
| `NodeSceneRenderer`, `ProgramRunner` | Run `renderer/render.mjs` with a budget, a process-tree kill, masked output and no `MBVE_*` variable | `adapter/out/external/`, ADR 0011 |
| `template/mbs-video/` | The five scene types, drawn frame by frame with `seek(scene, t)`, with the brand fonts | ADR 0010 |
| `RenderCommand` | `mbve render <note.md\|storyboard.json> [--out <video.mp4>] [--preview]` | `adapter/in/cli/RenderCommand.java` |

## Layering

The layer rules of [`conventions.md`](conventions.md) apply. The domain never imports Spring, JDBC or the Anthropic SDK. One PostgreSQL instance serves mb2e and mbve; each has its own schema and role (ADR 0008).

## Known debt

- The service has no health endpoint, so the container has no health check; `GET /api/videos` comes with P5.
- The server does not render yet: `RenderService.renderApproved` refuses every state but `approved`, and the approval comes with P5.
