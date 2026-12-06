---
title: Ship Node, the Chromium headless shell and ffmpeg in the mbve image
type: decision
status: current
updated: 2026-12-06
sources:
  - Dockerfile
  - docker-compose.yml
tags: [deployment]
---

# 0012 — Ship Node, the Chromium headless shell and ffmpeg in the mbve image

| Field | Value |
|---|---|
| Status | accepted |
| Date | 2026-12-06 |
| Deciders | Project owner (mbero/mbve#1) |
| Supersedes | none |
| Superseded by | none |

## Context

The server renders approved videos (P5), so the image needs the renderer and its programs. The runtime base `eclipse-temurin:25-jre` has none of them and no fonts.

## Decision

The image copies the `node` binary from `node:22-bookworm-slim`, installs the renderer from its lock file in a separate stage, installs ffmpeg from the distribution, and installs only the Chromium headless shell with its system libraries (`playwright-core install --with-deps --only-shell chromium`, `PLAYWRIGHT_BROWSERS_PATH=/opt/mbve/browsers`). `MBVE_RENDERER_DIR` points at `/opt/mbve/renderer`. The compose memory limit is 1 GB.

## Alternatives considered

| Option | Why we rejected it |
|---|---|
| The official Playwright image | About twice the size: it carries every browser and a Node runtime we do not need |
| A static ffmpeg build | One more binary to update by hand; the distribution package gets security updates |

## Consequences

**Positive:**

- `mbve render` works in the container with a read-only root and a `noexec` `/tmp` (tried on 2026-12-06).
- Measured on 2026-12-06 (Apple silicon, Rancher Desktop): a 46 s sample video rendered in 52 s with a peak of 784 MiB for the whole container; it also passed with a 1 GB limit.

**Negative — the cost we accept:**

- The image grows from about 0.6 GB to about 1.6 GB: Chromium with its libraries and ffmpeg take 865 MB, Node 122 MB.
- A render needs about 800 MB beside mb2e, PostgreSQL and Artemis on the 4 GB host (mbero/mb2e#3, step 2.1).

## Revisit when

The host runs out of memory during a render, or a smaller ffmpeg build is needed.
