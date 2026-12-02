---
title: Let Claude write a validated storyboard JSON from a closed scene catalog, never HTML
type: decision
status: current
updated: 2026-12-02
sources:
  - src/main/java/io/github/mbero/mbve/domain/model/Storyboard.java
  - src/main/java/io/github/mbero/mbve/domain/service/StoryboardValidator.java
  - src/main/java/io/github/mbero/mbve/adapter/out/external/ClaudeScriptWriter.java
  - src/main/resources/video/storyboard.schema.json
tags: [video]
---

# 0005 — Let Claude write a validated storyboard JSON from a closed scene catalog, never HTML

| Field | Value |
|---|---|
| Status | accepted |
| Date | 2026-12-02 |
| Deciders | Project owner (decision D6 of 2026-11-30, model and cost limit decided 2026-12-02) |
| Supersedes | none |
| Superseded by | none |

## Context

A video tells the content of one published note. A language model can write any text, including HTML or script and facts that are not in the note. The video look must stay the same across videos. Each call costs money, and a long note costs more.

## Decision

Claude writes a **storyboard**: a JSON document with a schema version, the narration language, a title and a list of scenes. Each scene picks a type from a closed catalog — `terminal`, `flow`, `tool-call`, `compare-table`, `quote` — gives the fields of that type and its narration. A new scene type needs a new decision. mbve validates the storyboard before it stores it as `script_ready`; an invalid storyboard ends as `refused` with the reason. The prompt allows only facts from the note. The model is `claude-sonnet-5-5`; each call has an output token cap (default 8000), and a note over the size limit (default 60000 characters) is refused before any call.

## Alternatives considered

| Option | Why we rejected it |
|---|---|
| The model writes HTML scenes | The look drifts, and generated markup can carry script |
| An open list of scene types | The renderer cannot draw a type it does not know |
| No validation | A broken storyboard would fail late, after paid narration |
| `claude-opus-5-5` | Higher cost; a structured JSON task does not need it (owner) |

## Consequences

**Positive:**

- The renderer gets data of a known shape.
- A wrong storyboard costs one API call and no narration.

**Negative — the cost we accept:**

- Every new scene type needs a schema change and a decision.
- A note above the size limit gets no video until the limit is raised.

## Revisit when

The scene catalog does not fit a note type the owner wants, or the refusal rate stays high.
