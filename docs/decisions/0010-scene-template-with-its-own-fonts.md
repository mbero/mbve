---
title: Draw the scenes from one HTML template that ships its own fonts
type: decision
status: current
updated: 2026-12-06
sources:
  - src/main/resources/template/mbs-video/scenes.js
  - src/main/resources/template/mbs-video/fonts.css
tags: [rendering]
---

# 0010 — Draw the scenes from one HTML template that ships its own fonts

| Field | Value |
|---|---|
| Status | accepted |
| Date | 2026-12-06 |
| Deciders | Project owner (mbero/mbve#1) |
| Supersedes | none |
| Superseded by | none |

## Context

A storyboard (ADR 0005) must become frames that look like the owner's prototype (`docs/assets/prototype/`): the MBS. black-and-white style, 1920×1080, 30 fps. The frames must be the same on the owner's Mac and in the container.

## Decision

The scene template lives at `src/main/resources/template/mbs-video/`. `scenes.js` builds the five scene types of the closed catalog from the storyboard and draws any moment with `seek(scene, t)`: no CSS animation clock, so each frame depends only on the scene and the time. Elements enter with opacity, blur and a short upward move; lines draw with `stroke-dashoffset`; each scene fades out in 0.4 s and has a thin progress bar. While no narration audio exists, a scene lasts `0.4 s + narration / 15 characters per second + 1 s`, at least as long as its animation and at most 60 s; the captions are the narration, split into sentences. Inter and Fira Code (SIL OFL 1.1) ship as WOFF2 files beside the template; the renderer refuses to draw when one of them does not load. Storyboard text is set as text, never as HTML. Headings were drawn plain at first; ADR 0013 added the highlighted part of the heading.

## Alternatives considered

| Option | Why we rejected it |
|---|---|
| Copy the prototype pages per note | They hold the note text in the code; the storyboard would not drive them |
| Fonts from the operating system | The container has none of the two, and the prototype fell back to DejaVu Sans Mono for that reason |
| A video library (Remotion, Motion Canvas) | A second build tool chain for five simple scene types |

## Consequences

**Positive:**

- Any moment of any scene can be drawn and looked at alone, which the preview uses.
- Polish text draws with the brand fonts (the latin-ext files).

**Negative — the cost we accept:**

- The template has a fixed layout per type: a very long text is made smaller, not moved to a second scene.
- Four font files (about 180 KB) live in the repository.

## Revisit when

The narration audio (P4) sets the scene lengths, or the owner wants a highlighted word or a fan-in flow (open questions in mbero/mbve#3).
