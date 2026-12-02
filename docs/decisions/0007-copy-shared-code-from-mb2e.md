---
title: Copy the code that mbve shares with mb2e instead of a shared library
type: decision
status: current
updated: 2026-12-02
sources:
  - src/main/java/io/github/mbero/mbve/domain/service/FrontMatter.java
  - src/main/java/io/github/mbero/mbve/domain/service/VideoSettings.java
  - src/main/java/io/github/mbero/mbve/domain/service/Js.java
tags: [architecture]
---

# 0007 — Copy the code that mbve shares with mb2e instead of a shared library

| Field | Value |
|---|---|
| Status | accepted |
| Date | 2026-12-02 |
| Deciders | Project owner (decision D13 of 2026-12-02) |
| Supersedes | none |
| Superseded by | none |

## Context

mbve needs a few pieces that mb2e already has: the front matter reader, the video settings reader, the step log and the allow-list of settings. A shared library needs a release process and a stable API.

## Decision

mbve **copies** these classes into `io.github.mbero.mbve` and keeps them with their tests. A copy may change on its own. The only contract between the services is the snapshot message (ADR 0003).

## Alternatives considered

| Option | Why we rejected it |
|---|---|
| A Maven dependency on mb2e | mb2e would need releases, a package registry and a stable API |
| A shared module | A third repository for a few small classes |

## Consequences

**Positive:**

- mbve builds and releases alone.

**Negative — the cost we accept:**

- The copies can drift; a fix in one repository must be carried to the other by hand.

## Revisit when

The copied code grows or changes often in both repositories.
