---
title: Local setup
type: context
status: draft
updated: 2026-12-06
sources:
  - pom.xml
tags: [setup]
---

# Local setup — mbve

1. Install a JDK 25 and Maven.
2. Start Docker. The store tests run PostgreSQL 18 in a container (Testcontainers). With Rancher Desktop set `DOCKER_HOST=unix://$HOME/.rd/docker.sock` and `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock`.
3. Run `mvn -q clean verify` in the repository root. No API key and no broker are needed: the tests use a local fake of the Claude API.
4. For `mbve render`: `npm ci --prefix renderer`, then `node renderer/node_modules/playwright-core/cli.js install --only-shell chromium` (about 200 MB in the Playwright cache), and ffmpeg on the `PATH` for a full render (`brew install ffmpeg`). With the renderer and Chromium installed, `RendererProgramTest` draws the sample storyboard; without them it is skipped. Set `MBVE_RENDERER_DIR=$PWD/renderer`.
5. The `MBVE_*` variables are in `README.md` (Settings) and `.env.example`.
