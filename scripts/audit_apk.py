"""Measure an existing APK; no estimated or prefilled benchmark results."""
import argparse
import hashlib
import json
import struct
from pathlib import Path
from zipfile import ZipFile


def elf_load_alignments(data: bytes) -> list[int]:
    """Read ELF64 little-endian PT_LOAD alignment from the actual packaged library."""
    if data[:6] != b"\x7fELF\x02\x01":
        raise ValueError("Expected a 64-bit little-endian Android ELF library")
    offset = struct.unpack_from("<Q", data, 32)[0]
    stride, count = struct.unpack_from("<HH", data, 54)
    return [struct.unpack_from("<Q", data, offset + i * stride + 48)[0]
            for i in range(count)
            if struct.unpack_from("<I", data, offset + i * stride)[0] == 1]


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
        native_alignments = {e.filename: elf_load_alignments(archive.read(e))
                             for e in entries if e.filename.startswith("lib/") and e.filename.endswith(".so")}
    size = path.stat().st_size
    with path.open("rb") as handle:
        digest = hashlib.file_digest(handle, "sha256").hexdigest()
    return {"file": path.name, "bytes": size, "mb_decimal": round(size / 1_000_000, 3),
            "mib": round(size / 1024**2, 3), "sha256": digest,
            "abis": abis, "groups": groups, "models": models,
            "native_elf_load_alignments": native_alignments,
            "under_80_decimal_mb": size <= 80_000_000,
            "under_50_decimal_mb_stretch": size <= 50_000_000}


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    parser.add_argument("--output", type=Path)
    parser.add_argument("--verify-offline-assets", action="store_true",
                        help="Verify every bundled model/support asset against the current pinned manifest")
    args = parser.parse_args()
    report = audit(args.apk)
    if args.verify_offline_assets:
        manifest = json.loads(Path(__file__).with_name("offline_assets.json").read_text(encoding="utf-8"))
        files = manifest["speech_files"] + [manifest["vad"]] + manifest["support_files"]
        with ZipFile(args.apk) as archive:
            for item in files:
                name = "assets/" + item["path"].split("/assets/", 1)[1]
                data = archive.read(name)
                assert len(data) == item["bytes"], f"Packaged size mismatch: {name}"
                assert hashlib.sha256(data).hexdigest() == item["sha256"], f"Packaged digest mismatch: {name}"
        report["verified_pinned_packaged_assets"] = len(files)
        assert report["under_80_decimal_mb"], "APK exceeds the 80,000,000-byte target"
        for name, alignments in report["native_elf_load_alignments"].items():
            if name.startswith("lib/arm64-v8a/"):
                assert alignments and all(value >= 16384 for value in alignments), f"ELF page alignment: {name}"
    result = json.dumps(report, indent=2)
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(result + "\n", encoding="utf-8")
    print(result)
