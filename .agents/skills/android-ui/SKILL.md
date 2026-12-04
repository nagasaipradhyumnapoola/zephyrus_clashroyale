---
name: android-ui
description: Inspect the Android UI hierarchy through python .agents/skills/android/scripts/android ui dump and ui find.
allowed-tools: Bash(python .agents/skills/android/scripts/android:*), Bash(adb:*)
argument-hint: optional element or screen details to inspect
---

Use:

- `python .agents/skills/android/scripts/android ui dump --json` for an overview
- `python .agents/skills/android/scripts/android ui find --by ... --value ... --json` for a specific element

Guidelines:

1. Prefer `resource-id`, then `text`, then `content-desc`.
2. Report the best match plus any ambiguity if there are multiple matches.
3. Include bounds, center coordinates, clickable/enabled state, and class when relevant.
4. If the element is missing, suggest `android-scroll` or a different screen.
