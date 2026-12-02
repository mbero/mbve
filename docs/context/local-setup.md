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
2. Run `mvn -q clean verify` in the repository root. No API key and no broker are needed: the tests use a local fake of the Claude API.
3. The CLI command and the server settings come in P2 (mbero/mbve#2); this file then lists the `MBVE_*` variables.
