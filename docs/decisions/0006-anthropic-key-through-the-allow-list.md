---
title: Pass the Anthropic API key only through the MBVE_ allow-list with a _FILE twin
type: decision
status: current
updated: 2026-12-02
sources:
  - src/main/java/io/github/mbero/mbve/adapter/out/external/ClaudeScriptWriter.java
tags: [video, security]
---

# 0006 — Pass the Anthropic API key only through the MBVE_ allow-list with a _FILE twin

| Field | Value |
|---|---|
| Status | accepted |
| Date | 2026-12-02 |
| Deciders | Project owner (decision D10 of 2026-11-30) |
| Supersedes | none |
| Superseded by | none |

## Context

The storyboard call needs an Anthropic API key. mb2e reads every secret through an allow-list of its own variables, with a `_FILE` twin for secret files, and never logs a secret. The Anthropic SDK reads `ANTHROPIC_API_KEY` from the environment by default.

## Decision

The key comes only from `MBVE_ANTHROPIC_API_KEY` or `MBVE_ANTHROPIC_API_KEY_FILE`, never from both. The service passes it to the client in code (`ClaudeScriptWriter` takes it in its constructor); it never reads `ANTHROPIC_API_KEY`. The key never reaches a log line, a report, an API answer or a child process. The allow-list reader comes with the server mode and the CLI (P2).

## Alternatives considered

| Option | Why we rejected it |
|---|---|
| The SDK default `ANTHROPIC_API_KEY` | It bypasses the allow-list and its `_FILE` twin |
| A key in `application.yaml` | A secret in a file of the image |

## Consequences

**Positive:**

- One rule for every secret of the service, as in mb2e.

**Negative — the cost we accept:**

- The operator must use the mbve name, not the name the Anthropic documentation shows.

## Revisit when

The service supports a second LLM provider or a cloud secret store.
