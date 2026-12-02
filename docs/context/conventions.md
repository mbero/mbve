---
title: Development conventions
type: context
status: draft
updated: 2026-12-02
sources:
  - pom.xml
  - src/main/java/io/github/mbero/mbve/domain/service/StoryboardService.java
  - src/main/java/io/github/mbero/mbve/domain/service/StoryboardValidator.java
  - src/test/java/io/github/mbero/mbve/domain/service/StoryboardServiceTest.java
tags: [conventions, code]
---

# Development conventions — mbve

> Load this file before you write or modify any code in this repository.

mbve follows the conventions of mb2e (ADR 0002). This file is the mb2e file of
2026-12-02, cut to what applies here; a rule that names an mb2e class shows the
pattern to follow when mbve gets the same kind of class. Java paths are below
`src/main/java/io/github/mbero/mbve/` or `src/test/java/io/github/mbero/mbve/`.

## Naming

| Element | Rule | Example |
|---|---|---|
| Package | `io.github.mbero.mbve.<layer>.<direction>.<technology>` | `io.github.mbero.mbve.adapter.out.persistence` |
| Class | A domain noun. No `Impl` suffix. A service ends with `Service`. An adapter starts with its technology. | `StoryboardService`, `PostgresVideoStore`, `ClaudeScriptWriter` |
| Inbound port | Ends with `UseCase` | `StoryboardUseCase` |
| Outbound port | A role noun, no prefix and no suffix | `VideoStore`, `ScriptWriter` |
| Shell command class | Ends with `Command` | `RunCommand` |
| Data holder | A Java `record` | `Video`, `VideoSnapshot` |
| Exception | Ends with `Failure` or `Refusal`, extends `RuntimeException` | `StoreFailure`, `ScriptFailure` |
| Test class | `<ClassUnderTest>Test`, package-private | `StoryboardServiceTest` |
| Test method | A camelCase sentence that states the behaviour | `aTemporaryFailureIsTriedAgainOnTheNextRun` |
| Database table | Plural snake_case noun; columns in snake_case | `videos`, `updated_at` |
| Configuration key | `mbve.<kebab-case>` | `mbve.video.keep-files` |

## Package structure

```text
io.github.mbero.mbve
├── adapter
│   ├── in.shell           shell commands (P2)
│   ├── in.messaging       the Artemis listener (P2)
│   ├── out.persistence    PostgreSQL and the video files
│   └── out.external       the Claude API
├── domain
│   ├── model              records
│   ├── port.in            use case interfaces
│   ├── port.out           interfaces to the outside
│   └── service            the logic
└── infrastructure.config  Spring wiring and properties
```

**Rule:** this project groups by layer, not by feature. Put a new class in the
package of its layer.

## Layering

| Layer | May call | Must not call |
|---|---|---|
| `adapter.in.shell` | `domain.port.in`, `domain.model`, `adapter.in.log` | `adapter.out`, `domain.service` |
| `adapter.in.web` | `domain.port.in`, `domain.model`, `adapter.in.log`, Spring Web | `adapter.out`, `domain.service`, `adapter.in.shell` |
| `adapter.in.log` | `domain.model` | `adapter.out`, `domain.service` |
| `domain.service` | `domain.model`, `domain.port` | Spring, `adapter`, `infrastructure` |
| `adapter.out` | `domain.port.out`, `domain.model` | `adapter.in`, `domain.service` |
| `infrastructure.config` | all layers | — |

See [`architecture.md`](architecture.md) for the evidence.

## Code style

- One public type for each file.
- Helper classes of `domain.service` are `final`, package-private, and have a private constructor (`domain/service/StoryboardValidator.java`).
- Domain services take their dependencies through the constructor. They have no Spring annotation (`domain/service/StoryboardService.java`).
- A record makes a defensive copy of each list (`domain/model/VideoSnapshot.java`).
- Indentation is four spaces; lines stay below 125 characters.
- Each class has a Javadoc block. The first sentence is a summary in the third person. A block has at most five lines.
- A comment explains **why**, never **what**.
- No lint or format tool exists. Match the formatting of the surrounding file.

## Tests

| Test type | Framework | Naming | Runs with |
|---|---|---|---|
| Unit | JUnit 5, AssertJ | `<ClassUnderTest>Test` | `mvn test` |
| Spring context | `SpringApplication.run` in a test | `MbveApplicationTest` | `mvn test` |
| Adapter | a real PostgreSQL in Docker (Testcontainers), one fresh schema per test; a local `HttpServer` that plays the Claude API | `PostgresVideoStoreTest`, `ClaudeScriptWriterTest` | `mvn test` |

**Rules:**

- Every new unit of observable behaviour gets a test.
- A test name states the behaviour, not the method name.
- Tests use hand-written fakes of the ports, never a mock library (`domain/service/InMemoryVideoStore.java`).
  `pom.xml` excludes Mockito from `spring-boot-starter-test`, so a Mockito import does not compile.
- No test calls the real Claude API or needs an API key.

## Error handling

- `StoreFailure` (PostgreSQL, files) and `ScriptFailure` (Claude API) are the failures of the ports.
- A video that meets a temporary failure ends as `failed` and is tried again on the next run; a storyboard that cannot be made from this revision ends as `refused` with the reason.
- An error text never holds a key, note text or a storyboard.

## Commits and branches

| Item | Rule |
|---|---|
| Branch name | `<type>/<kebab-or-snake-slug>`, as in mb2e |
| Commit subject | `type(scope): imperative subject` (Conventional Commits), as in mb2e |
| Ticket reference | Not used; the issue number goes into the pull request text |

**The agent never commits, pushes, or creates a branch without an explicit request.**

## Code review checklist

- [ ] The change does what the request asks, and nothing more.
- [ ] Error paths are handled and tested.
- [ ] No secret, token, or absolute machine path in the diff.
- [ ] New behaviour has a test.
- [ ] Public API changes are documented.
- [ ] `mvn -q clean verify` passes.
- [ ] The README and `docs/` agree with the code.
- [ ] A decision worth remembering became an ADR.

## Common traps in this codebase

- **Symptom:** `./mvnw: no such file or directory`. **Cause:** the project has no Maven wrapper. **Fix:** use `mvn`.
- **Symptom:** `Could not find a valid Docker environment`. **Cause:** Rancher Desktop or Colima listens on another socket. **Fix:** set `DOCKER_HOST` and `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE` (README, Build).
- **Symptom:** the Claude adapter test expects an `Authorization: Bearer` header, not `x-api-key`. **Cause:** the Anthropic Java SDK 3.3.0 sends the key that way. **Fix:** none needed.

## What could not be verified

- No person confirmed these conventions. They describe the code as it is.
