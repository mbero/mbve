---
title: How a storyboard becomes a silent video
type: knowledge
status: current
updated: 2026-12-06
sources:
  - src/main/resources/template/mbs-video/scenes.js
  - renderer/render.mjs
  - src/main/java/io/github/mbero/mbve/adapter/out/external/NodeSceneRenderer.java
  - src/main/java/io/github/mbero/mbve/domain/service/RenderService.java
tags: [rendering]
---

# How a storyboard becomes a silent video

```mermaid
flowchart LR
    S["RenderService"] -->|"check (before any paid call)"| R["NodeSceneRenderer"]
    S -->|"storyboard"| R
    R -->|"template + input.json"| N["node render.mjs"]
    N -->|"seek(scene, t)<br/>one JPEG per frame"| C["Chromium"]
    N -->|"frames"| F["ffmpeg<br/>one MP4 per scene"]
    F -->|"concat, -c copy"| V["video.mp4"]
```

1. `RenderService` asks the renderer to check its programs. A missing Node, Chromium or ffmpeg is a refusal that names it, and no storyboard call is paid.
2. For a note it writes the storyboard (`DraftService`); a storyboard file is only validated. A stored video renders only in the state `approved`.
3. `NodeSceneRenderer` copies `template/mbs-video/` (listed in its `files.txt`) and writes `input.json` with the storyboard and the path line (`~/knowledge-hub/<folder>/<note>`).
4. `render.mjs` loads the template, waits for both brand fonts, and draws each frame with `window.seek(scene, t)`. It stops when a font does not load.
5. ffmpeg encodes each scene; the scenes are joined without re-encoding.

## Headings

A scene heading may carry `highlight`, a part of the heading copied exactly; the template draws it as a white box with black text (ADR 0013).

## Scene lengths

Until the narration audio exists (P4), a scene lasts `0.4 s + narration characters / 15 + 1 s`, at least as long as its own animation and at most 60 s. The captions are the narration, one sentence at a time; a sentence longer than 110 characters is cut at a space.

## Trying it

```bash
npm ci --prefix renderer
node renderer/node_modules/playwright-core/cli.js install --only-shell chromium
java -jar target/mbve.jar render src/test/resources/video/sample-storyboard.json --preview
```

The preview writes `sample-storyboard-preview-NN.jpg`, one still per scene at its busiest moment, and needs no ffmpeg. A full render needs ffmpeg on the `PATH`.

## Numbers

| Measure | Value | Where |
|---|---|---|
| Sample video (5 scenes) | 45.9 s | `src/test/resources/video/sample-storyboard.json` |
| Render time in the container | 52 s | Apple silicon, Rancher Desktop, 2026-12-06 |
| Peak memory of the container | 784 MiB | same run |
| File size | 1.4 MB | same run |
