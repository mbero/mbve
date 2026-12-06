---
title: Render with an external Node program, run like a git command
type: decision
status: current
updated: 2026-12-06
sources:
  - renderer/render.mjs
  - src/main/java/io/github/mbero/mbve/adapter/out/external/NodeSceneRenderer.java
  - src/main/java/io/github/mbero/mbve/adapter/out/external/ProgramRunner.java
tags: [rendering, security]
---

# 0011 — Render with an external Node program, run like a git command

| Field | Value |
|---|---|
| Status | accepted |
| Date | 2026-12-06 |
| Deciders | Project owner (mbero/mbve#1) |
| Supersedes | none |
| Superseded by | none |

## Context

Drawing HTML into frames needs a browser, and encoding needs ffmpeg. Neither runs inside the JVM. The domain must stay plain Java (D8).

## Decision

The outbound port `SceneRenderer` has one adapter, `NodeSceneRenderer`. It copies the template from the classpath into a work folder and runs `node render.mjs` (Playwright `playwright-core`, the Chromium headless shell, ffmpeg) the way mb2e runs git: a time budget in minutes (`MBVE_RENDER_BUDGET_MINUTES`, default 15) after which the whole process tree is killed, the output masked for the Anthropic key, and an environment without any `MBVE_*` variable. The program screenshots each frame as a JPEG (quality 92) and pipes it into ffmpeg (libx264, CRF 18, yuv420p, TV range), one MP4 per scene, joined with the concat demuxer and `-c copy`. The page may load only local files. `render.mjs --check` starts Chromium once and looks for ffmpeg; exit code 3 names the missing program. The use case runs this check before the paid storyboard call; a missing program is a refusal, a failed render a failure. A preview draws one still per scene at its busiest moment and needs no ffmpeg.

## Alternatives considered

| Option | Why we rejected it |
|---|---|
| Playwright for Java | Still needs Node for its driver and the same browser; the frames would leave the JVM anyway |
| A headless browser service in its own container | One more service on a 4 GB host for a job that runs a few times a month |

## Consequences

**Positive:**

- A missing Node, Chromium or ffmpeg costs no API call and the refusal names it.
- The renderer can be tried alone: `node renderer/render.mjs --input ... --preview`.

**Negative — the cost we accept:**

- The renderer has its own dependency file (`renderer/package-lock.json`) and needs `npm ci` locally.
- Chromium gets its own home folder (`--home`) and `TMPDIR` in the work folder, because the container root is read-only.

## Revisit when

A render on the host takes longer than the budget, or the narration (P4) adds an audio track to join.
