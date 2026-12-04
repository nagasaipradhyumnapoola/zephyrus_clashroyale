---
name: android-debug
description: Debug Android issues using python .agents/skills/android/scripts/android device, screenshot, app, and debug commands.
allowed-tools: Bash(python .agents/skills/android/scripts/android:*), Bash(adb:*)
argument-hint: issue to investigate
---

Debugging workflow:

1. Collect context with `python .agents/skills/android/scripts/android device info --json`, `python .agents/skills/android/scripts/android app current --json`, and `python .agents/skills/android/scripts/android screenshot --json`.
2. If reproducing a bug, clear logs first with `python .agents/skills/android/scripts/android debug clear-logs --json`. To reproduce from a clean app state, use `python .agents/skills/android/scripts/android app clear --package <pkg> --json` before relaunching.
3. Collect logs with `python .agents/skills/android/scripts/android debug logs --json`, adding `--package` and `--level` when relevant.
4. Correlate the logs with the current screen and the user's report.
5. Report:
   - what happened
   - the strongest evidence
   - likely root cause
   - the next debugging step

Use raw `adb` only for diagnostics not yet covered by the command layer.
