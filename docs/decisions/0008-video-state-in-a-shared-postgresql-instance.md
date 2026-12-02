---
title: Keep the video state in PostgreSQL, one instance shared with mb2e, one schema per service
type: decision
status: current
updated: 2026-12-02
sources:
  - src/main/java/io/github/mbero/mbve/domain/port/out/VideoStore.java
  - src/main/java/io/github/mbero/mbve/adapter/out/persistence/PostgresVideoStore.java
  - src/main/java/io/github/mbero/mbve/adapter/out/persistence/DatabaseSchema.java
  - src/main/resources/db/migration/V1__create_videos.sql
tags: [video, database]
---

# 0008 — Keep the video state in PostgreSQL, one instance shared with mb2e, one schema per service

| Field | Value |
|---|---|
| Status | accepted |
| Date | 2026-12-02 |
| Deciders | Project owner (2026-12-02) |
| Supersedes | [0004](0004-video-state-in-sqlite-and-files-on-the-volume.md) |
| Superseded by | none |

## Context

ADR 0004 kept the video state in a SQLite file. The owner wants mb2e and mbve to run on a production-style stack and to practise it. Both services run on one small host (Mikrus 3.5: 4 GB RAM, LXC container), beside an Artemis broker and, later, a renderer. A second database server per service would take memory that the renderer needs.

## Decision

The video state lives in **PostgreSQL 18**. The host runs **one** PostgreSQL instance for both services. Each service has **its own schema and its own role**: the role `mbve` owns the schema `mbve` and has no rights on the schema `mb2e`, and the other way round. **Flyway** creates and migrates the schema from `src/main/resources/db/migration` (`DatabaseSchema`). The adapter `PostgresVideoStore` uses plain JDBC on a `DataSource`; the storyboard is a `jsonb` column and the times are `timestamptz`. The instance is tuned small (for example `shared_buffers=64MB`, `max_connections=20`). Store tests run against a real PostgreSQL in Docker (Testcontainers), one fresh schema per test. The files of the 20 newest videos stay on the workspace volume, as ADR 0004 decided; older files are deleted, their rows stay.

## Alternatives considered

| Option | Why we rejected it |
|---|---|
| Keep SQLite (ADR 0004) | Lightest, but not the production stack the owner wants to practise |
| One PostgreSQL instance per service | Twice the memory on a 4 GB host |
| The shared PostgreSQL of the hosting provider | Version 12 without support, 200 MB per database, may be suspended at any time |
| One schema for both services | One service could read or break the tables of the other |
| Hibernate / JPA | A handful of queries; plain JDBC keeps the adapter small and explicit |

## Consequences

**Positive:**

- A standard database with roles, `pg_dump` backups and remote tools.
- Each service changes its own schema with its own migrations.

**Negative — the cost we accept:**

- One more container on the host, about 100–200 MB of memory.
- A backup now needs `pg_dump` beside the volume copy.
- The tests need Docker.

## Revisit when

The host runs out of memory, or the services move to separate hosts.
