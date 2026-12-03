---
title: Toolchain
type: context
status: current
updated: 2026-12-03
sources:
  - pom.xml
  - .github/workflows/build.yml
tags: [toolchain]
---

# Toolchain — mbve

| Tool | Version | Evidence |
|---|---|---|
| Java | 25 | `pom.xml` `java.version` |
| Spring Boot | 3.5.16 | `pom.xml` parent |
| Maven | 3.9 or newer, no wrapper | |
| PostgreSQL JDBC, Flyway | from the Spring Boot parent | `pom.xml` |
| PostgreSQL (tests) | 18, image `postgres:18-alpine` | `TestDatabase.java` |
| Testcontainers | from the Spring Boot parent; needs Docker | `pom.xml` |
| Anthropic Java SDK | 3.3.0 | `pom.xml` |
| ActiveMQ Artemis client (server in tests) | from the Spring Boot parent | `pom.xml`; `commons-logging` excluded |
| JaCoCo | 0.8.14; minimum 90 % lines, 75 % branches | `pom.xml` |

| Task | Command |
|---|---|
| Build and test with coverage | `mvn -q clean verify` |
| Tests only | `mvn test` |
| One test class | `mvn -q test -Dtest=StoryboardServiceTest -Djacoco.skip=true` |
| Write one storyboard | `java -jar target/mbve.jar storyboard <note.md> [--json]` |
| Run the service | `java -jar target/mbve.jar serve` |
| Knowledge-base check | `bootstrap/check.sh` |

CI: `.github/workflows/build.yml` runs `mvn -q -B clean verify` on every pull request; `knowledge-base.yml` runs the knowledge-base check.
