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
4. **mbve renders, narrates and uploads.** The scenes become an MP4 with captions (`mbve render` works now). *(coming: P4–P5)* After your approval the narration uses your cloned voice, and the video goes to YouTube as private.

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

> **Status:** early. The storyboard part works end to end: the queue listener, the `mbve storyboard` command, the Claude adapter and the store are built and tested. `mbve render` draws a storyboard into a silent MP4 with captions. The approval, the narration and the upload come next (P4–P5). See the [board](https://github.com/users/mbero/projects/9) and the epic [#1](https://github.com/mbero/mbve/issues/1).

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
- For real storyboards: an Anthropic API key.
- For the server mode: a PostgreSQL 18 database, an ActiveMQ Artemis broker and a running mb2e that sends to it.
- For `mbve render`: Node 20 or newer, the renderer dependency and its Chromium (`npm ci --prefix renderer`, then `node renderer/node_modules/playwright-core/cli.js install --only-shell chromium`), and ffmpeg on the `PATH` (a `--preview` needs no ffmpeg). The container image has all of them.
- For the tests: Docker. The store and server tests start a PostgreSQL container (Testcontainers); the broker runs inside the test. The renderer test runs only where the renderer and Chromium are installed.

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

## Run it

Write the storyboard of one local note. No broker and no database are involved; the note needs a valid `video.revision`, its tags do not count.

```bash
export MBVE_ANTHROPIC_API_KEY=...        # or MBVE_ANTHROPIC_API_KEY_FILE=/path/to/key
java -jar target/mbve.jar storyboard notes/ai/mcp.md          # prints the storyboard JSON
java -jar target/mbve.jar storyboard notes/ai/mcp.md --json   # prints {outcome, note, reason, storyboard}
```

Exit codes: `0` a storyboard, `1` a failed call (try again), `2` a refused note, `64` a wrong command, `78` a missing or wrong setting.

Render a video. A storyboard file costs no API call; a note first gets its storyboard from Claude:

```bash
export MBVE_RENDERER_DIR=$PWD/renderer      # the image sets /opt/mbve/renderer
java -jar target/mbve.jar render src/test/resources/video/sample-storyboard.json --preview   # one still per scene
java -jar target/mbve.jar render src/test/resources/video/sample-storyboard.json             # sample-storyboard.mp4
java -jar target/mbve.jar render notes/ai/mcp.md --out mcp.mp4                               # needs the API key
```

Exit codes: `0` a video, `1` a failed render or call (try again), `2` a refusal (a missing Node, Chromium or ffmpeg is named), `64` a wrong command, `78` a missing or wrong setting. In the container, after `docker compose build`: `docker run --rm --read-only --tmpfs /tmp -v "$PWD/notes:/work" mbve:dev render /work/mcp.json`.

Run the service. It takes each snapshot of mb2e from the queue, writes the missing storyboards and stores them. PostgreSQL and the Artemis broker run in the compose file of [mb2e](https://github.com/mbero/mb2e); start that one first. The mbve container joins its Docker network `mb2e` and reads the shared passwords from its secrets folder:

```bash
mkdir -p secrets && chmod 700 secrets
printf '%s\n' "$YOUR_ANTHROPIC_KEY" > secrets/anthropic_api_key   # git-ignored
echo "MB2E_SECRETS_DIR=/opt/mb2e/secrets" > .env                    # the secrets folder of the mb2e compose
docker compose up -d --build
docker compose logs -f mbve
docker compose stop      # finishes the run in progress, at most 150 seconds
```

The container has a 512 MB memory limit and exits with code 143 after `docker compose stop`, the normal code of a JVM that received SIGTERM. Other `MBVE_*` settings (for example `MBVE_CLAUDE_MODEL`) go into the same `.env`.

Without containers, export the variables of `.env.example` and run `java -jar target/mbve.jar serve`.

The service has no web server and no health check yet. It logs one `step=` line per event on the logger `mbve.step`:

| Line | When |
|---|---|
| `step=start outcome=started queue=... schema=... model=...` | after the start |
| `step=broker outcome=connected\|unavailable` | when the broker connection changes; mbve tries again every 5 s |
| `step=video outcome=ok\|failed\|refused traceId=... scriptReady=N refused=N failed=N withdrawn=N skipped=N` | once per snapshot |
| `step=storyboard outcome=<state> note=... revision=N reason=...` | once per video that changed state |

### Settings

Settings are `MBVE_*` variables (`.env.example`). Any other variable has no effect. A secret may come from `NAME_FILE` instead of `NAME`, never both.

| Variable | Required | Default | Meaning |
|---|---|---|---|
| `MBVE_ANTHROPIC_API_KEY` | yes | | The Claude API key; or `MBVE_ANTHROPIC_API_KEY_FILE`. |
| `MBVE_CLAUDE_MODEL` | no | `claude-sonnet-5-5` | The model that writes the storyboards. |
| `MBVE_CLAUDE_MAX_OUTPUT_TOKENS` | no | `8000` | The output token cap of one call, 1000 to 64000. |
| `MBVE_CLAUDE_TIMEOUT_SECONDS` | no | `120` | The time budget of one call, 10 to 600. |
| `MBVE_MAX_NOTE_CHARACTERS` | no | `60000` | A longer note is refused before any call. |
| `MBVE_DB_URL` | server | | `jdbc:postgresql://<host>[:<port>]/<database>`, no parameters. |
| `MBVE_DB_USER`, `MBVE_DB_PASSWORD` | server | | The PostgreSQL role of mbve; or `MBVE_DB_PASSWORD_FILE`. |
| `MBVE_DB_SCHEMA` | no | `mbve` | Flyway creates and migrates it at start; a database that cannot be reached stops the start. |
| `MBVE_BROKER_URL` | server | | `tcp://<host>:<port>` of ActiveMQ Artemis. |
| `MBVE_BROKER_USER`, `MBVE_BROKER_PASSWORD` | no | | The broker login; both or neither. |
| `MBVE_QUEUE` | no | `mb2e.video.snapshots` | The queue that mb2e sends to. |
| `MBVE_WORKSPACE` | no | `/var/lib/mbve` | The video files live in `<workspace>/videos/`. |
| `MBVE_KEEP_FILES` | no | `20` | The newest videos that keep their files. |
| `MBVE_RENDERER_DIR` | no | `/opt/mbve/renderer` | The folder of `render.mjs` and its installed dependency. |
| `MBVE_RENDER_BUDGET_MINUTES` | no | `15` | A render that takes longer is stopped with its child processes, 1 to 120. |

## Safety nets

- **Only public notes.** mbve never reads the vault; it gets the text of qualified notes from mb2e, or one note file you name.
- **The key stays in the process.** The Anthropic key comes only from `MBVE_ANTHROPIC_API_KEY` or its `_FILE` twin. It never reaches a log line, a report or a child process.
- **Cost caps.** A note over `MBVE_MAX_NOTE_CHARACTERS` (default 60000) is refused before any call, and each call has an output token cap (`MBVE_CLAUDE_MAX_OUTPUT_TOKENS`, default 8000).
- **The renderer stays in its box.** It gets no `MBVE_*` variable, may load only local files, and is stopped with all its child processes after `MBVE_RENDER_BUDGET_MINUTES`.
- **Bounded disk use.** Only the newest videos keep their files (`MBVE_KEEP_FILES`, default 20).
- **No endless retries.** A malformed message is refused once. A run that fails (for example the database is down) comes back at most 5 times, then it is dropped and logged; the next snapshot of mb2e brings the same notes again.

## Under the hood

Hexagonal architecture with a plain-Java domain, Spring Boot 3.5, PostgreSQL with Flyway migrations, as in mb2e. Start with [`AGENTS.md`](AGENTS.md) and [`docs/INDEX.md`](docs/INDEX.md); the decisions are in [`docs/decisions/`](docs/decisions/README.md).

## License

All rights reserved. The code is public for reading only; any other use needs the owner's written permission. See [`LICENSE`](LICENSE).
