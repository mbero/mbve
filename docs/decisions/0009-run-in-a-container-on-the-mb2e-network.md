---
title: Run mbve in its own container on the Docker network of the mb2e compose
type: decision
status: current
updated: 2026-12-06
sources:
  - Dockerfile
  - docker-compose.yml
tags: [deployment]
---

# 0009 — Run mbve in its own container on the Docker network of the mb2e compose

| Field | Value |
|---|---|
| Status | accepted |
| Date | 2026-12-06 |
| Deciders | Project owner (2026-12-06) |
| Supersedes | none |
| Superseded by | none |

## Context

mbve needs the PostgreSQL instance (ADR 0008) and the Artemis broker (ADR 0003) that it shares with mb2e. The owner decided that both run in the compose file of mb2e (mb2e ADR 0016).

## Decision

mbve has its own image (Java 25 JRE, non-root user `10002`, the command `serve`) and its own compose file. The compose file joins the external Docker network `mb2e`, reaches `postgres:5432` and `artemis:61616`, and reads the passwords of the role `mbve` and of the broker login `apps` from the secrets folder of the mb2e compose (`MB2E_SECRETS_DIR`). The Anthropic key is a secret file of mbve. The container is read-only with a `tmpfs` `/tmp`, has a 512 MB memory limit, and gets 150 s to stop, longer than one Claude call.

## Alternatives considered

| Option | Why we rejected it |
|---|---|
| Own PostgreSQL and broker in the mbve compose | Two instances of each on a 4 GB host |
| mbve as a service in the mb2e compose | mbve could not be built and updated from its own repository |

## Consequences

**Positive:**

- mbve is built, updated and stopped alone; a local run on 2026-12-06 took about 190 MB while idle.

**Negative — the cost we accept:**

- The mb2e compose must run first, and both compose files must agree on the network name and the password files.

## Revisit when

The renderer (P3) adds Chromium and ffmpeg to the image, or mbve must run on another host.
