---
name: android-device
description: Manage Android devices and emulators through python .agents/skills/android/scripts/android device commands.
allowed-tools: Bash(python .agents/skills/android/scripts/android:*), Bash(adb:*), Bash(emulator:*)
argument-hint: device or emulator action to perform
---

Use:

- `python .agents/skills/android/scripts/android device list --json`
- `python .agents/skills/android/scripts/android device info --json`
- `python .agents/skills/android/scripts/android device avds --json`
- `python .agents/skills/android/scripts/android device start-emulator --avd-name ... --json`

Guidelines:

1. Report connected devices first when the request is ambiguous.
2. Use explicit device IDs when multiple devices are attached.
3. After starting an emulator, wait for boot completion before handing control back.
