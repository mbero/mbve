---
title: The scene prototype
type: context
status: current
updated: 2026-12-06
sources:
  - docs/assets/prototype/mcp.html
tags: [rendering, design]
---

# The scene prototype

The design reference of the renderer (ADR 0010). It is not code that mbve runs.

| File | What it is |
|---|---|
| `mcp.html` | Four scenes of the note `AI/MCP_VS_API_ENG.md` as one page; `window.seek(scene, t)` draws any moment, `window.DUR` holds the scene lengths. |
| `scenes.html` | An earlier three-scene prototype (Flowable BPMN, CMMN, DMN). |
| `render.js` | The prototype renderer. Its Playwright and Chrome paths belong to another machine. |

The target video `mcp-vs-api-mbs.mp4` (4 scenes, 34 s, 1920×1080, 30 fps, 1.1 MB) stays outside the repository; the owner keeps it. Whether it goes into git or Git LFS is an open question in mbero/mbve#3.

| Catalog type | Prototype scene |
|---|---|
| `terminal` | `mcp.html` scene 0 |
| `flow` | `mcp.html` scene 1; the prototype fans three sources into one box, the template draws the steps left to right |
| `tool-call` | `mcp.html` scene 2 |
| `compare-table` | `mcp.html` scene 3, `scenes.html` scene 2 |
| `quote` | none; designed in the same style |
