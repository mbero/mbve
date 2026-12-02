---
title: Make the video engine a separate service beside mb2e, with a CLI and a server mode
type: decision
status: current
updated: 2026-12-02
sources:
  - pom.xml
  - src/main/java/io/github/mbero/mbve/MbveApplication.java
tags: [architecture]
---

# 0002 — Make the video engine a separate service beside mb2e, with a CLI and a server mode

| Field | Value |
|---|---|
| Status | accepted |
| Date | 2026-12-02 |
| Deciders | Project owner (2026-12-02) |
| Supersedes | none |
| Superseded by | none |

## Context

The video work was planned inside mb2e (mb2e decisions 0014-0017, never merged). It brings a paid API, a heavy renderer (Chromium, ffmpeg) and its own life cycle. mb2e deploys a static site and must stay small and fast. The owner wants to run and change the video work on its own.

## Decision

The video work lives in its own repository and service, **mbve**, with the same stack (Spring Boot 3.5, Java 25, Maven, SQLite) and the same conventions as mb2e. mbve has two modes, like mb2e: a **local CLI** that works on one note file without a broker or a database, and a **server mode** on the owner's host that takes the candidates from mb2e (ADR 0003). The code is published for reading only; all rights reserved (`LICENSE`).

## Alternatives considered

| Option | Why we rejected it |
|---|---|
| Keep the video work in mb2e | One image would carry Chromium and ffmpeg, and a video fault could hold a deployment |
| A library that mb2e loads | Separate code, but still one process and one image |

## Consequences

**Positive:**

- mb2e stays as it is, apart from one message sender.
- The video work can be released, restarted and scaled alone.

**Negative — the cost we accept:**

- Two services, two images and two sets of settings on one small host.
- Shared code is copied (ADR 0007).

## Revisit when

The two services need the same data so often that a shared library or one service is simpler.
