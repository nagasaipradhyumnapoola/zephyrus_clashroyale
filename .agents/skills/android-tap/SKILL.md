---
name: android-tap
description: Tap Android elements or coordinates through python .agents/skills/android/scripts/android input commands.
allowed-tools: Bash(python .agents/skills/android/scripts/android:*), Bash(adb:*)
argument-hint: element or coordinates to tap
---

Default to semantic tapping:

1. If the target is described by text, resource-id, or content description, run `python .agents/skills/android/scripts/android input tap-element ... --json`. Use `--by any` unless you already know which field the app uses â€” icon-only controls often expose only `content-desc`, so `--by text` can miss them.
2. If the user gave coordinates, run `python .agents/skills/android/scripts/android input tap --x ... --y ... --json`.
3. After tapping, verify the result with `python .agents/skills/android/scripts/android ui dump --json` or `python .agents/skills/android/scripts/android wait element ... --json`.

If the target is not visible, switch to `android-scroll` before falling back to raw coordinates.
