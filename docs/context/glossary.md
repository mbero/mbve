---
title: Glossary
type: context
status: draft
updated: 2026-12-02
sources:
  - src/main/java/io/github/mbero/mbve/domain/model/VideoSnapshot.java
  - src/main/java/io/github/mbero/mbve/domain/model/Storyboard.java
  - src/main/java/io/github/mbero/mbve/domain/model/Video.java
tags: [glossary]
---

# Glossary — mbve

| Term | Meaning | In code | Not to confuse with |
|---|---|---|---|
| Snapshot | One message from mb2e with all video candidates of one deployment | `VideoSnapshot` | A git snapshot |
| Video candidate | A published note with the video tag and valid video settings, with its text | `VideoSnapshot.Candidate` | Any note of the vault |
| Video revision | The number in `video.revision`; only a new number makes a new video | `Video.revision` | A git revision |
| Storyboard | The JSON that Claude writes: title, language and scenes with narration | `Storyboard` | A video file |
| Scene catalog | The closed list of scene types: `terminal`, `flow`, `tool-call`, `compare-table`, `quote` | `Storyboard.SCENE_TYPES` | A template |
| Withdrawn | The state of a video whose note is no longer a candidate | `Video.WITHDRAWN` | Deleted |
