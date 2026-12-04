---
name: zephyrus-github-workflow
description: Use when committing completed ZEPHYRUS phases, writing conventional commit messages, managing branches, or pushing verified work to origin.
---

# ZEPHYRUS Git & GitHub Workflow

## Scope
Standardizes phase-by-phase version control, clean commits, secret hygiene, and pushing verified deliverables to `https://github.com/nagasaipradhyumnapoola/zephyrus_clashroyale.git`.

## Activation Criteria
- **Use when:** Completing any phase, reviewing `git status` / `git diff`, committing, tagging, or pushing to `origin`.
- **Pair with:** `finishing-a-development-branch`, `requesting-code-review`.

## Implementation Guidance
- **Preserve Baseline:** Never force-push or rewrite `clash-commander-baseline`. Work cleanly on `main` (or feature branches merged after verification).
- **Phase Gate Before Commit:** Never commit broken or unverified code. Before `git commit`, run `cargo test`, `:app:assembleDebug` (or release checks), update `IMPLEMENTATION_STATUS.md`, `CHANGELOG.md`, `task_plan.md`, `progress.md`, and resolve or log any defects in `BUGS.md`.
- **Conventional Commits:** Use concise scopes matching project history: `feat(orchestration): ...`, `feat(ui): ...`, `perf(apk): ...`, `test(qa): ...`, `docs(release): ...`, `chore(skills): ...`.
- **Secret Hygiene:** Verify `.gitignore` excludes `local.properties`, `*.jks`, `*.keystore`, temporary scratch artifacts, and large unpinned downloads.

## Constraints
- Never disclose GitHub tokens, keystore passwords, or credentials in commits, logs, or docs.

## Measurable Verification
- `git status` is clean after commit and `git push origin main` succeeds with exit code `0`.
- `git log -n 1 --stat` matches the documented phase deliverables.
