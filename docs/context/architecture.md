---
title: Architecture
type: context
status: draft
updated: 2026-12-02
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
mb2e ──snapshot (JSON)──> Artemis queue ──> [P2] listener ──> StoryboardUseCase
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
| `FrontMatter`, `VideoSettings` | Copied from mb2e for the local CLI (P2) | ADR 0007 |

## Layering

The layer rules of [`conventions.md`](conventions.md) apply. The domain never imports Spring, JDBC or the Anthropic SDK. One PostgreSQL instance serves mb2e and mbve; each has its own schema and role (ADR 0008).

## Known debt

- The Artemis listener, the CLI command, the settings allow-list and the step log are not built yet (P2 S05–S07).
