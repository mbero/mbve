# mbve
Markdown based video engine
<br>
<img width="900" height="440" alt="mbve_logo" src="docs/assets/mbve-logo.png" />

## What's this?

You publish notes with [mb2e](https://github.com/mbero/mb2e). Some of them deserve a short video. **mbve** turns such a note into a narrated tutorial video: 1920×1080, 30 fps, the same black-and-white look as the site. You approve each storyboard before anything paid happens, and you publish on YouTube yourself.

It works in four steps:

1. **You mark a note for a video.** Besides `blog-ready`, the note gets the tag `video-ready` and a `video.revision` number in its front matter.
2. **mb2e hands the candidates over.** After each successful deployment, mb2e sends one message with every candidate to a queue. Only notes that are on the site leave mb2e.
3. **mbve writes a storyboard.** Claude turns the note text into a storyboard: a list of scenes from a fixed catalog, each with its narration. mbve checks it and stores it.
4. **mbve renders, narrates and uploads.** *(coming: P3–P5)* After your approval the scenes become an MP4 with your cloned voice, uploaded to YouTube as private.

```mermaid
flowchart LR
    V["🗂️ Obsidian vault"] -->|"blog-ready +<br/>video-ready"| M["📰 mb2e<br/>deploys the site"]
    M -->|"one snapshot<br/>per deployment"| Q["📬 Artemis queue"]
    Q --> E["🎬 mbve"]
    E -->|"note text only"| C["🤖 Claude API"]
    C -->|"storyboard JSON"| E
    E -->|"checked storyboard"| S["🐘 PostgreSQL<br/>(schema mbve)"]
```

A new video is made only when `video.revision` changes, never on every edit.

> **Status:** early. The storyboard part (domain, store, Claude adapter) is built and tested. The queue listener, the `mbve storyboard` command, the renderer and the upload come next. See the [board](https://github.com/users/mbero/projects/9) and the epic [#1](https://github.com/mbero/mbve/issues/1).

## Marking a note for a video

A note qualifies only when it carries **both** tags, so a video never exposes a private note. The video settings are flat keys in the front matter:

```markdown
---
title: What is MCP
tags: [blog-ready, video-ready]
video.lang: en
video.length: short
video.voice: owner
video.revision: 1
---
```

| Key | Required | Values |
|---|---|---|
| `video.revision` | yes | a positive whole number; raise it to get a new video |
| `video.lang` | no | a language code such as `en` or `pl`; empty means the language of the note |
| `video.length` | no | `short` (about 1 minute, up to 4 scenes) or `standard` (3–5 minutes, 3–12 scenes); empty means `short` |
| `video.voice` | no | the narrator voice, one short name (P4) |

Check which notes qualify, and why the others don't, with mb2e: `mb2e video --dry-run`.

## The storyboard

Claude never writes HTML. It fills a storyboard from a closed catalog of scene types:

| Scene | Shows |
|---|---|
| `terminal` | up to 12 lines of a terminal session |
| `flow` | 2–6 steps of a process |
| `tool-call` | a tool, its request and its response |
| `compare-table` | 2–3 columns and up to 8 rows |
| `quote` | one sentence from the note, with its source |

Every scene has its narration. The prompt allows only facts from the note. An invalid storyboard is stored as `refused` with the reason, and the same revision is not tried again.

## Video states

| State | Meaning |
|---|---|
| `detected` | the note qualifies; the storyboard is not written yet |
| `script_ready` | a valid storyboard is stored |
| `refused` | no storyboard can be made from this revision; raise `video.revision` to try again |
| `failed` | a temporary failure, such as an unreachable API; the next run tries again |
| `withdrawn` | the note lost a tag or is gone; its row and storyboard stay |

## What you need

- JDK 25 and Maven 3.9+ (there is no Maven wrapper).
- For real storyboards: an Anthropic API key (P2).
- For the server mode: a PostgreSQL 18 database, an ActiveMQ Artemis broker and a running mb2e (P2).
- For the tests: Docker. The store tests start a PostgreSQL container (Testcontainers).

## Build

```bash
mvn -q clean verify
```

This runs every test with coverage (minimum 90 % lines, 75 % branches). No test calls the real Claude API or needs a key.

With Rancher Desktop or Colima, Docker listens on another socket. Tell Testcontainers where it is, for example:

```bash
export DOCKER_HOST=unix://$HOME/.rd/docker.sock
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

## Safety nets

- **Only public notes.** mbve never reads the vault; it gets the text of qualified notes from mb2e, or one note file you name.
- **The key stays in the process.** The Anthropic key comes only from `MBVE_ANTHROPIC_API_KEY` or its `_FILE` twin. It never reaches a log line, a report or a child process.
- **Cost caps.** A note over 60000 characters is refused before any call, and each call has an output token cap.
- **Bounded disk use.** Only the 20 newest videos keep their files.

## Under the hood

Hexagonal architecture with a plain-Java domain, Spring Boot 3.5, PostgreSQL with Flyway migrations, as in mb2e. Start with [`AGENTS.md`](AGENTS.md) and [`docs/INDEX.md`](docs/INDEX.md); the decisions are in [`docs/decisions/`](docs/decisions/README.md).

## License

All rights reserved. The code is public for reading only; any other use needs the owner's written permission. See [`LICENSE`](LICENSE).
