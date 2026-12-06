---
title: Architecture Decision Records
type: context
status: current
updated: 2026-12-06
sources: []
tags: [meta, decisions]
---

# Architecture Decision Records

An ADR records **one choice, the alternatives, and the reason**. It answers the
question a new person asks six months later: *why is it built this way?*

## Rules

1. **One decision per file.** Never bundle two choices.
2. **Numbered and immutable.** `NNNN-kebab-slug.md`, numbers never reused.
   Once a record is `accepted`, you do not edit it.
3. **To change a decision, write a new ADR** that supersedes the old one. Then
   set the old record to `status: superseded` and link forward to the new one.
   That single edit is the only edit an accepted ADR ever receives.
4. **Record the alternatives you rejected.** An ADR without rejected options is
   a note, not a decision.
5. **Record the consequences, including the bad ones.** A decision with no cost
   was not a decision.
6. **Write it when the choice is made**, not at the end of the project.

## What deserves an ADR

- A choice between two libraries, patterns, or protocols.
- A boundary: what this service owns and what it does not.
- A deliberate exception to a convention.
- A choice to accept technical debt, and the trigger to revisit it.

**Not an ADR:** a bug fix, a rename, a dependency version bump, a task list.

## Status values

| Status | Meaning |
|---|---|
| `proposed` | Written, not yet agreed |
| `accepted` | In force |
| `superseded` | Replaced. The body names the replacement. |
| `deprecated` | No longer applies, with no replacement |

## Index

| # | Title | Status | Date |
|---|---|---|---|
| [0001](0001-record-architecture-decisions.md) | Record architecture decisions | accepted | 2026-11-06 |
| [0002](0002-mbve-is-a-separate-service-beside-mb2e.md) | Make the video engine a separate service beside mb2e, with a CLI and a server mode | accepted | 2026-12-02 |
| [0003](0003-candidates-arrive-as-one-snapshot-over-artemis.md) | Receive the video candidates as one snapshot message per mb2e deployment over ActiveMQ Artemis | accepted | 2026-12-02 |
| [0004](0004-video-state-in-sqlite-and-files-on-the-volume.md) | Keep the video state in the SQLite file mbve.db and the video files on the workspace volume | superseded | 2026-12-02 |
| [0005](0005-storyboard-json-from-a-closed-scene-catalog.md) | Let Claude write a validated storyboard JSON from a closed scene catalog, never HTML | accepted | 2026-12-02 |
| [0006](0006-anthropic-key-through-the-allow-list.md) | Pass the Anthropic API key only through the MBVE_ allow-list with a _FILE twin | accepted | 2026-12-02 |
| [0007](0007-copy-shared-code-from-mb2e.md) | Copy the code that mbve shares with mb2e instead of a shared library | accepted | 2026-12-02 |
| [0008](0008-video-state-in-a-shared-postgresql-instance.md) | Keep the video state in PostgreSQL, one instance shared with mb2e, one schema per service | accepted | 2026-12-02 |
| [0009](0009-run-in-a-container-on-the-mb2e-network.md) | Run mbve in its own container on the Docker network of the mb2e compose | accepted | 2026-12-06 |
| [0010](0010-scene-template-with-its-own-fonts.md) | Draw the scenes from one HTML template that ships its own fonts | accepted | 2026-12-06 |
| [0011](0011-scene-renderer-runs-an-external-node-program.md) | Render with an external Node program, run like a git command | accepted | 2026-12-06 |
| [0012](0012-image-carries-node-chromium-and-ffmpeg.md) | Ship Node, the Chromium headless shell and ffmpeg in the mbve image | accepted | 2026-12-06 |
| [0013](0013-heading-highlight-in-the-storyboard.md) | Add an optional highlighted part of the heading to the storyboard; keep flow steps linear | accepted | 2026-12-06 |

> Add a row for every new ADR. `bootstrap/check.sh` reports a file missing from
> this table.

Start from [`_template.md`](_template.md).
