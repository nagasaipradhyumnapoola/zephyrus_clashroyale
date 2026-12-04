"""Validate committed offline dependency identities without downloading model weights."""
import hashlib
import json
from pathlib import Path, PurePosixPath
import re


def verify(root: Path) -> int:
    manifest = json.loads((root / "scripts/offline_assets.json").read_text(encoding="utf-8"))
    assert manifest["schema"] == 1
    entries = (manifest["speech_files"] + [manifest["vad"]]
               + manifest["native_libraries"] + manifest["support_files"])
    assert len(entries) == 14, f"Expected 14 pinned files, got {len(entries)}"
    assert len({item["path"] for item in entries}) == len(entries), "Duplicate asset paths"
    for item in entries:
        path = PurePosixPath(item["path"])
        assert not path.is_absolute() and ".." not in path.parts, f"Unsafe asset path: {path}"
        assert isinstance(item["bytes"], int) and item["bytes"] > 0
        assert re.fullmatch(r"[0-9a-f]{64}", item["sha256"]), f"Invalid digest: {path}"
    # These five files are committed. Weights/native binaries are verified during
    # the Windows APK build by verify_offline_assets.ps1, never silently skipped.
    for item in manifest["support_files"]:
        data = (root / item["path"]).read_bytes()
        assert len(data) == item["bytes"], f"Size mismatch: {item['path']}"
        assert hashlib.sha256(data).hexdigest() == item["sha256"], f"Digest mismatch: {item['path']}"
    cards = json.loads((root / "app/src/main/assets/card-data.json").read_text(encoding="utf-8"))
    assert len(cards) >= 100
    classes = json.loads((root / "app/src/main/assets/card_classes.json").read_text(encoding="utf-8"))
    assert set(classes) == {str(i) for i in range(103)}, "Classifier indices must be 0..102"
    print(f"Verified {len(entries)} pinned identities, 5 committed checksums, "
          f"{len(cards)} card entries and 103 logits / {len(set(classes.values()))} unique labels.")
    return len(entries)


if __name__ == "__main__":
    verify(Path(__file__).resolve().parents[1])
