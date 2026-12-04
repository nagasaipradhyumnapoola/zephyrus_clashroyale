---
name: android-gesture
description: Perform Android gestures through python .agents/skills/android/scripts/android input commands.
allowed-tools: Bash(python .agents/skills/android/scripts/android:*), Bash(adb:*)
argument-hint: gesture to perform
---

Map requests to command-layer actions:

- tap: `input tap`
- long press: `input long-press` (default 600ms, tune with `--duration`)
- swipe / drag: `input swipe`
- double tap: `input double-tap` (tune tap spacing with `--gap`)

If the user names an element instead of coordinates, resolve it first with `ui find` or `input tap-element`.

After the gesture, verify with `ui dump` or `screenshot`.
