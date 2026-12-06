---
title: Add an optional highlighted part of the heading to the storyboard; keep flow steps linear
type: decision
status: current
updated: 2026-12-06
sources:
  - src/main/resources/video/storyboard.schema.json
  - src/main/java/io/github/mbero/mbve/domain/service/StoryboardValidator.java
  - src/main/resources/template/mbs-video/scenes.js
tags: [storyboard, rendering]
---

# 0013 — Add an optional highlighted part of the heading to the storyboard; keep flow steps linear

| Field | Value |
|---|---|
| Status | accepted |
| Date | 2026-12-06 |
| Deciders | Project owner (2026-12-06, mbero/mbve#3) |
| Supersedes | none; it changes the schema of ADR 0005 and one sentence of ADR 0010 |
| Superseded by | none |

## Context

The prototype draws one word or phrase of each heading as a white box with black text. The storyboard schema of ADR 0005 had no field for it, so ADR 0010 drew headings plain. The prototype also fans three sources into one box in a flow scene; the schema has linear `steps` only.

## Decision

Every scene may carry `highlight`: at most 40 characters, copied exactly from its heading. The validator refuses a highlight without a heading or one that the heading does not contain. The template draws the first place where the heading contains it as a white box. The field is optional and additive, so `schemaVersion` stays 1 and stored storyboards stay valid. The prompt asks Claude to name the key word of a heading in this field. `flow` keeps its linear `steps`; there is no fan-in.

## Alternatives considered

| Option | Why we rejected it |
|---|---|
| Drop the effect | The owner wants the look of the prototype |
| Mark the word inside the heading text (for example `*word*`) | Text with markup breaks the rule that storyboard text is plain |
| Fan-in `flow` with several inputs | The owner keeps linear steps; a fan-in needs a new field and a second layout |
| `schemaVersion` 2 | The change only adds an optional field; mb2e and the stored rows do not need a new version |

## Consequences

**Positive:**

- The headings look like the prototype (checked on the sample storyboard, 2026-12-06).

**Negative — the cost we accept:**

- One more field that Claude can fill wrongly; a wrong highlight refuses the whole storyboard, as every other invalid field does.

## Revisit when

The headings need more than one highlighted part, or a note needs a flow with several inputs.
