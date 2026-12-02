---
title: Receive the video candidates as one snapshot message per mb2e deployment over ActiveMQ Artemis
type: decision
status: current
updated: 2026-12-02
sources:
  - src/main/java/io/github/mbero/mbve/domain/model/VideoSnapshot.java
  - src/main/java/io/github/mbero/mbve/domain/service/StoryboardService.java
tags: [architecture, messaging]
---

# 0003 — Receive the video candidates as one snapshot message per mb2e deployment over ActiveMQ Artemis

| Field | Value |
|---|---|
| Status | accepted |
| Date | 2026-12-02 |
| Deciders | Project owner (2026-12-02; revises decision D5 of 2026-11-30) |
| Supersedes | none |
| Superseded by | none |

## Context

mb2e selects the video candidates: a note needs both `blog-ready` and `video-ready` and valid video settings (mb2e ADRs 0010-0012). mbve must never read a private note. A deployment must not wait for video work, and mbve may be down while mb2e deploys.

## Decision

After each successful deployment, mb2e publishes **one snapshot message** to an **ActiveMQ Artemis** queue. The snapshot holds a schema version, the trace id, the two tags, every candidate (path, `video.revision`, `video.lang`, `video.length`, `video.voice`, the text below the front matter) and the rejected notes with their reason but without text. mbve consumes it with one worker. A note whose revision is already stored is skipped; a note that is missing from the snapshot becomes `withdrawn`. A snapshot of another schema version starts no work. mbve never reads the vault.

## Alternatives considered

| Option | Why we rejected it |
|---|---|
| mb2e calls an mbve HTTP endpoint | A call fails while mbve is down, and mb2e must retry it |
| mbve clones the notes repository itself | mbve would see every private note and repeat the selection rules |
| One message per note | mbve cannot see which notes lost a tag without extra withdraw messages |
| ActiveMQ Classic | The older line; Artemis is the current one with an official image |

## Consequences

**Positive:**

- Only qualified, public note text leaves mb2e.
- A message waits on the broker while mbve is down.
- The snapshot carries the whole state, so a lost message is repaired by the next one.

**Negative — the cost we accept:**

- One more container (the broker) on the host.
- A large vault gives a large message; the note size limit of mbve still applies.
- The snapshot is a shared contract: a change needs a new schema version on both sides.

## Revisit when

The snapshot grows past the broker message limit, or mbve needs a reply channel to mb2e (P6).
