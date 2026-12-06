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
| `mcp-vs-api-mbs.mp4` | The target look: 4 scenes, 34 s, 1920×1080, 30 fps, 1.1 MB. Captions stand in for the narration. |

The MP4 is in git itself, not in Git LFS (owner, 2026-12-06): it is small and does not change.

| Catalog type | Prototype scene |
|---|---|
| `terminal` | `mcp.html` scene 0 |
| `flow` | `mcp.html` scene 1; the prototype fans three sources into one box, the template keeps the steps left to right (ADR 0013) |
| `tool-call` | `mcp.html` scene 2 |
| `compare-table` | `mcp.html` scene 3, `scenes.html` scene 2 |
| `quote` | none; designed in the same style |

The highlighted word of each prototype heading is the storyboard field `highlight` (ADR 0013).
