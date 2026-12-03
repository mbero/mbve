---
title: How a snapshot of mb2e becomes stored storyboards, and how the CLI writes one
type: knowledge
status: current
updated: 2026-12-03
sources:
  - src/main/java/io/github/mbero/mbve/adapter/in/messaging/SnapshotListener.java
  - src/main/java/io/github/mbero/mbve/adapter/in/cli/StoryboardCommand.java
  - src/main/java/io/github/mbero/mbve/domain/service/DraftService.java
  - src/main/java/io/github/mbero/mbve/domain/service/ScriptStep.java
  - src/main/java/io/github/mbero/mbve/MbveEnvironment.java
  - src/main/java/io/github/mbero/mbve/adapter/in/log/StepLog.java
tags: [server-mode, cli, messaging]
---

# Snapshot intake and the storyboard command

## Summary

- `mbve serve` takes one snapshot message at a time from the queue and runs `StoryboardService` on it; the message is acknowledged after the run.
- A malformed message is refused once; a failed run comes back at most 5 times.
- `mbve storyboard <note.md>` writes one storyboard with the same rules and stores nothing.

---

## Q: What happens to one snapshot message?

**Date:** 2026-12-03
**Answered from:** code

### Answer

1. The worker thread `mbve-snapshots` holds one transacted JMS session on the queue (default `mb2e.video.snapshots`).
2. A message that is no text message, has another `schemaVersion` property, is no JSON snapshot, or has a candidate without a note path or a positive revision is logged as `step=video outcome=refused` and acknowledged. It never runs.
3. A valid snapshot is one `StoryboardService.run`. After the run the session commits, and the step lines are written.
4. An exception in the run (for example `StoreFailure`) rolls the message back. The broker delivers it again at once. At delivery 5 (`SnapshotListener.MAX_DELIVERIES`) the message is acknowledged and dropped. The next snapshot of mb2e brings the full state again.
5. A broker that cannot be reached gives one `step=broker outcome=unavailable` line; the worker tries again every 5 s and logs `connected` when it is back.
6. A setting that a note does not have arrives as `null` and is stored as an empty text.

### Evidence

- `adapter/in/messaging/SnapshotListener.java`; tests `SnapshotListenerTest` (embedded broker) and `ServerModeEndToEndTest` (PostgreSQL, broker and a local Claude stand-in).

---

## Q: What does `mbve storyboard` check?

**Date:** 2026-12-03
**Answered from:** code

### Answer

1. The file must be a readable UTF-8 `.md` file of at most 1 MB.
2. `DraftService` checks the `video.*` settings (a valid `video.revision` is required; tags do not count).
3. `ScriptStep` is the step that the server run uses too: the text below the front matter must not be empty or longer than `MBVE_MAX_NOTE_CHARACTERS`; then Claude writes the storyboard and `StoryboardValidator` checks it.
4. Exit codes: `0` a storyboard, `1` a failed call, `2` a refused note, `64` a wrong command, `78` a wrong setting.

### Evidence

- `adapter/in/cli/StoryboardCommand.java`, `domain/service/DraftService.java`, `MbveApplication.java`; tests `StoryboardCommandTest`, `DraftServiceTest`, `MbveApplicationTest`.
