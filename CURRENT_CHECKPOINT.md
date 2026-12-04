# Current work-in-progress checkpoint — 2026-12-04

The user requested that all work so far be committed and pushed before further changes. This snapshot is **not a completed phase or a new verified APK release**. The published RC1 APKs remain unchanged.

## Included work

- INT8 English Zipformer `en-2023-06-26`, BPE vocabulary and actual per-stream deck/context bias; stale deck revisions reject delayed transcript callbacks.
- Bare `Stop` routes through the existing stop-companion path and discards pending simulator work.
- Experimental shorter endpoint setting, VAD completion gate and rejection of utterances longer than 15 seconds. The current endpoint experiment still truncates word endings and is unfinished.
- Version code 2 / `1.0.0-rc.2`, compressed native-library packaging and mandatory dependency checks before building.
- Pinned model/native identities in `scripts/offline_assets.json`, verified restoration and a build gate that rejects missing or corrupted dependencies.
- Expanded speech, permission/recorder and long-utterance regression tests.

## Latest observed verification

| Check | Result and limit |
|---|---|
| Rust tests / Clippy | 34 host tests passed; Clippy passed with warnings denied |
| Debug application and instrumentation build | Passed after the current runtime edits |
| Latest complete Android debug run | 36 tests, 4 failures, 76.561 seconds on the isolated API35 x86_64 emulator |
| Earlier seven-phrase generated-audio pipeline | Passed in 24.157 seconds before the shorter endpoint experiment; this does not establish the latest configuration as passing |
| Actual emulator recorder/AppOps lifecycle | Passed independently in 30.139 seconds; host audio disabled, no physical microphone validation |
| Dependency restoration | Clean restoration verified all 14 pinned files; missing and same-size-corrupted model fixtures were rejected |

The four open Android failures are:

1. The speech test receives a truncated cancellation (`cance`) and returns `IGNORE`; the faster endpoint also produced incomplete final words such as `sto`.
2. The vision smoke test expects 103 supported card keys but receives 102. The label file and actual ONNX output both contain 103 classes; investigate the supported-key mapping before changing the assertion.
3. The raw recognizer emits `AND` on synthetic silence, failing its empty-transcript assertion. VAD/controller suppression must be verified; no claim of an unintended action is made from this raw output alone.
4. One HUD test still calls the test rule's `setContent` after MainActivity has already set its content.

Minified-release instrumentation, final signed RC2 APKs, physical ARM64 behavior, human speech accuracy, acoustic latency and live-match acceptance remain unverified. No publisher-authorized game action adapter has been supplied; live dispatch remains blocked.

## Source, assets and ownership

All project source, tests, scripts and the generated BPE vocabulary belong in Git. Large speech/native dependencies remain local and are restored by `scripts/bootstrap_sherpa_deps.ps1`; their exact hashes are committed. Private signing credentials remain only in the original local workspace and are excluded from source archives and Git.

The repository is owned and maintained by `nagasaipradhyumnapoola`. Main's new history has only that account's commits; required original/third-party license notices and archived history are preserved. The last visible homepage check still showed a stale two-person contributor widget even though the contributors API listed only the owner. Visible-widget cleanup is not yet verified.
