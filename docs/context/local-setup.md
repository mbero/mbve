---
title: Local setup
type: context
status: draft
updated: 2026-12-02
sources:
  - pom.xml
tags: [setup]
---

# Local setup — mbve

1. Install a JDK 25 and Maven.
2. Start Docker. The store tests run PostgreSQL 18 in a container (Testcontainers). With Rancher Desktop set `DOCKER_HOST=unix://$HOME/.rd/docker.sock` and `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock`.
3. Run `mvn -q clean verify` in the repository root. No API key and no broker are needed: the tests use a local fake of the Claude API.
4. The CLI command and the server settings come in P2 (mbero/mbve#2); this file then lists the `MBVE_*` variables.
