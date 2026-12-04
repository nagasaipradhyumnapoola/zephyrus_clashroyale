# Repository history and complete project files

The maintainer requested a new `main` history on 2026-12-04. Its initial commit is an import of the existing ZEPHYRUS project snapshot, authored by Naga Sai (`nagasaipradhyumnapoola`). This commit authorship identifies who imported and maintains this repository; the original foundation and third-party code retain their copyrights and attribution in LICENSE, ATTRIBUTION.md and app/src/main/assets/THIRD_PARTY_NOTICES.txt.

## Preserved references

- `zephyrus-history-before-main-cleanup`: complete previous project history through `997ab31e42f521e51b5b508846a0dafa641b37ca`.
- `clash-commander-baseline`: original comparison baseline at `d627a26f5b6ac2d0c85f7b4a3cd25da9cceb0cc2`.
- `v1.0.0-rc.1`: exact existing APK implementation source at `30aa69c46c4fbe652f8aeec9c4da156543957e4f`.

Do not merge the archived history back into main solely to restore access to an old commit; doing so would also restore its ancestry to the default branch. The archived branch and tags remain directly available.

## Files and verification limits

The Git repository contains the application source, Rust core, JNI/C bridge, tests, Gradle/Cargo configuration, build scripts, licenses and documentation. The RC1 release's source-with-offline-models ZIP additionally includes the ignored ASR/VAD models and ARM64/x86_64 native inference libraries, with a per-file manifest. It is a pinned source snapshot for the existing candidate; later repository documentation is available on main.

Private signing credentials and installed Android/JDK/Rust toolchains are not public project assets. BUILD.md describes the prerequisites.

Project inventory completeness is separate from feature acceptance. Subsequent RC2 engineering fixed the reproduced speech/lifecycle defects and passed local end-to-end suites; current results and unverified physical/gameplay acceptance are in BUGS.md and TEST_REPORT.md. Repository-history changes themselves do not establish runtime correctness or enable live-game actions.
