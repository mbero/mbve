---
title: Project exceptions to the global coding rules
type: lesson
status: current
updated: 2026-12-02
sources:
  - pom.xml
tags: [qa, rules]
---

# Project exceptions

> Loaded at session start after the global rules. An entry here wins over a global rule.

## [P-TEST-01] No mock library at all (overrides R-TEST-03)
- Rule: tests use hand-written fakes of the ports, also at the boundaries. Mockito is not on the class path.
- Why: the same rule as in mb2e (owner, 2026-11-25).
- Verification: test — `pom.xml` excludes `org.mockito` from `spring-boot-starter-test`, so a Mockito import does not compile.

## [P-SEC-01] No private link in a committed file
- Rule: before a file goes into this repository, remove every private URL: claude.ai artifact links, private dashboards, operator hosts.
- Why: the repository is public.
- Verification: manual — `grep -rn 'claude.ai/' docs src README.md` returns nothing.

## [P-SEC-02] No note text, storyboard or key in a log line or an error
- Rule: a log line and an error text name the note path, the revision and the reason only.
- Why: a note can hold text that the owner has not published yet, and a key must never leave the process.
- Verification: manual — review every new log line and exception message.
