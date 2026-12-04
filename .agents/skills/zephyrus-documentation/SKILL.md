---
name: zephyrus-documentation
description: Use when writing or updating ZEPHYRUS technical docs, planning memory files, SKILLS.md, AGENTS.md, or any Phase 10 deliverable markdown file.
---

# ZEPHYRUS Documentation & Continuity Standards

## Scope
Maintains accurate, non-duplicative engineering documentation across planning files (`task_plan.md`, `findings.md`, `progress.md`, `IMPLEMENTATION_STATUS.md`, `DECISIONS.md`, `BUGS.md`), skill registries (`AGENTS.md`, `SKILLS.md`), and release docs (`README.md`, `ARCHITECTURE.md`, `BUILD.md`, `TEST_REPORT.md`, `BENCHMARK_REPORT.md`, `APK_SIZE_REPORT.md`, `PRIVACY.md`, `ATTRIBUTION.md`, `MODEL_LICENSES.md`, `CHANGELOG.md`, `RELEASE_INSTRUCTIONS.md`).

## Activation Criteria
- **Use when:** Completing a phase, updating architectural decisions, recording test/benchmark evidence, or authoring any markdown deliverable.

## Implementation Guidance
- **Single Source of Truth:** Avoid duplicating instructions across files; `AGENTS.md` routes responsibilities cleanly, `SKILLS.md` tracks skill provenance/versions, `DECISIONS.md` tracks ADRs, and `BUGS.md` tracks defects.
- **Evidence-First Claims:** Every file path, symbol name, byte count, test count, latency number, and device/emulator check cited in docs must come directly from observed tool output after the latest edit. Clearly label emulator-verified vs physical-device-untested limitations.
- **Clickable Links:** Use relative markdown links inside repo docs and verified URLs for upstream attributions.

## Constraints
- Never fabricate benchmarks, fake test passes, or claim mocked/disconnected code is production-ready.

## Measurable Verification
- All linked files in `README.md`, `AGENTS.md`, and `SKILLS.md` exist on disk.
- `check-complete.ps1 -Validate -PlanFile task_plan.md` exits `0`.
