"""Measure an existing APK; no estimated or prefilled benchmark results."""
import argparse
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile


def audit(path: Path) -> dict:
    with ZipFile(path) as archive:
        entries = archive.infolist()
        groups: dict[str, dict] = {}
        for entry in entries:
            name = entry.filename
            if name.startswith("lib/"):
                group = "/".join(name.split("/")[:2])
            elif name.startswith("assets/sherpa-"):
                group = "speech_models"
            elif name.startswith("assets/") and name.endswith(".onnx"):
                group = "other_models"
            elif name.startswith("classes") and name.endswith(".dex"):
                group = "dex"
            elif name.startswith("res/") or name == "resources.arsc":
                group = "resources"
            else:
                group = "other"
            bucket = groups.setdefault(group, {"compressed_bytes": 0, "raw_bytes": 0, "files": 0})
            bucket["compressed_bytes"] += entry.compress_size
            bucket["raw_bytes"] += entry.file_size
            bucket["files"] += 1
        models = {
            e.filename: {"raw_bytes": e.file_size, "sha256": hashlib.sha256(archive.read(e)).hexdigest()}
            for e in entries if e.filename.endswith(".onnx") or e.filename.endswith("/tokens.txt")
        }
        abis = sorted({e.filename.split("/")[1] for e in entries if e.filename.startswith("lib/")})
    size = path.stat().st_size
    with path.open("rb") as handle:
        digest = hashlib.file_digest(handle, "sha256").hexdigest()
    return {"file": path.name, "bytes": size, "mb_decimal": round(size / 1_000_000, 3),
            "mib": round(size / 1024**2, 3), "sha256": digest,
            "abis": abis, "groups": groups, "models": models,
            "under_80_decimal_mb": size <= 80_000_000,
            "under_50_decimal_mb_stretch": size <= 50_000_000}


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    result = json.dumps(audit(args.apk), indent=2)
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(result + "\n", encoding="utf-8")
    print(result)
