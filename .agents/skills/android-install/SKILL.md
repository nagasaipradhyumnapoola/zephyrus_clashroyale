---
name: android-install
description: Install and launch an Android APK through python .agents/skills/android/scripts/android app commands.
allowed-tools: Bash(python .agents/skills/android/scripts/android:*), Bash(adb:*), Glob
argument-hint: path or name of the APK to install
---

Install flow:

1. Resolve the APK path with `Glob` if needed.
2. Run `python .agents/skills/android/scripts/android app install --apk <path> --json`.
3. If the command returns a package name, launch it with `python .agents/skills/android/scripts/android app launch --package <package> --json`.
4. If the package name is unknown, stop and ask for it instead of guessing.
5. Verify launch with `python .agents/skills/android/scripts/android app current --json` and `python .agents/skills/android/scripts/android screenshot --json`.

Do not infer the package from unrelated shell output such as a recent package list.
