---
title: Ecosystem
type: context
status: draft
updated: 2026-12-06
sources:
  - src/main/java/io/github/mbero/mbve/domain/model/VideoSnapshot.java
tags: [ecosystem]
---

# Ecosystem — mbve

| System | Direction | Contract | Evidence |
|---|---|---|---|
| mb2e (github.com/mbero/mb2e) | in | One snapshot message per successful deployment over an ActiveMQ Artemis queue | ADR 0003, mbero/mb2e#19 |
| PostgreSQL 18 | out | One instance on the host shared with mb2e; mbve uses only its schema `mbve` and its role | ADR 0008 |
| The mb2e compose file | runtime | Runs PostgreSQL and the Artemis broker on the Docker network `mb2e`; the mbve compose joins it | ADR 0009, mb2e ADR 0016 |
| Claude API | out | Messages API with a JSON schema output format; model `claude-sonnet-5-5` | `ClaudeScriptWriter.java`, ADR 0005 |
| ElevenLabs | out | Narration (P4) | mbero/mbve#4 |
| YouTube Data API | out | Private upload (P5) | mbero/mbve#5 |

## The snapshot contract (schema version 1)

```json
{
  "schemaVersion": 1,
  "traceId": "uuid of the mb2e deployment",
  "siteTag": "blog-ready",
  "videoTag": "video-ready",
  "candidates": [
    {"note": "ai/mcp.md", "revision": 2, "lang": "en", "length": "short", "voice": "", "text": "note text below the front matter"}
  ],
  "rejected": [
    {"note": "private/plan.md", "reason": "not on the site: the note does not carry the tag 'blog-ready'"}
  ]
}
```

A rejected note never carries its text. A change of this shape needs a new `schemaVersion` on both sides; mbve refuses a snapshot of another version.
