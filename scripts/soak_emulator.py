"""Observe an explicitly enabled, foreground Practice microphone session over real time.

Start Practice Mic through the app before running. Host audio may be disabled.
This measures idle emulator stability, not human speech, gameplay, or physical RAM.
It sends Home on completion/failure to end the test microphone scope.
"""
import argparse
import json
from pathlib import Path
import re
import statistics
import subprocess
import time


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial", required=True)
    parser.add_argument("--seconds", type=int, default=1800)
    parser.add_argument("--interval", type=int, default=15)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if args.seconds <= 0 or args.interval <= 0:
        parser.error("Duration and sampling interval must be positive")
    package = "com.zephyrus.controller"

    def adb(*command: str) -> str:
        return subprocess.check_output([args.adb, "-s", args.serial, *command],
                                       text=True, errors="replace", timeout=20).strip()

    started = time.monotonic()
    rows = []
    failure = None
    initial_pid = None
    old_timeout = adb("shell", "settings", "get", "system", "screen_off_timeout")
    report = {"scope": "Standalone signed APK, foreground voice-armed idle emulator; no host audio",
              "requested_seconds": args.seconds, "physical_device": False,
              "speech_or_gameplay_accuracy_measured": False, "samples": rows}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    try:
        if adb("shell", "getprop", "ro.kernel.qemu") != "1":
            raise RuntimeError("This QA command is scoped to an Android emulator")
        adb("shell", "settings", "put", "system", "screen_off_timeout", str((args.seconds + 120) * 1000))
        while True:
            pid = adb("shell", "pidof", "-s", package)
            if not pid:
                raise RuntimeError("App process stopped")
            initial_pid = initial_pid or pid
            if pid != initial_pid:
                raise RuntimeError("App process restarted")
            focus = adb("shell", "dumpsys", "window")
            focused_line = next((line for line in focus.splitlines() if "mCurrentFocus=" in line), "")
            services = adb("shell", "dumpsys", "activity", "services", package)
            appops = adb("shell", "appops", "get", package, "RECORD_AUDIO")
            enabled = adb("shell", "settings", "get", "secure", "enabled_accessibility_services")
            memory = adb("shell", "dumpsys", "meminfo", package)
            pss = re.search(r"TOTAL PSS:\s+(\d+)", memory)
            row = {"elapsed_seconds": round(time.monotonic() - started, 3), "pid": pid,
                   "pss_kib": int(pss.group(1)) if pss else None,
                   "foreground": package + "/" in focused_line,
                   "speech_service": ".speech.SpeechService" in services,
                   "recorder_appop_running": "(running)" in appops,
                   "accessibility_enabled": package + "/" in enabled,
                   "record_audio_appop": appops}
            rows.append(row)
            for key in ("foreground", "speech_service", "recorder_appop_running", "accessibility_enabled"):
                if not row[key]:
                    raise RuntimeError(f"Stability condition failed: {key}; {row}")
            report["elapsed_seconds"] = row["elapsed_seconds"]
            args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
            if len(rows) == 1 or len(rows) % 4 == 0:
                print(f"Observed {row['elapsed_seconds']:.0f}s, PSS={row['pss_kib']} KiB, recorder and accessibility active", flush=True)
            remaining = args.seconds - (time.monotonic() - started)
            if remaining <= 0:
                break
            time.sleep(min(args.interval, remaining))
    except Exception as error:
        failure = str(error)
    finally:
        report["elapsed_seconds"] = round(time.monotonic() - started, 3)
        report["pass"] = failure is None and report["elapsed_seconds"] >= args.seconds
        report["failure"] = failure
        values = [row["pss_kib"] for row in rows if row["pss_kib"] is not None]
        if values:
            report["pss_kib"] = {"minimum": min(values), "maximum": max(values), "median": statistics.median(values)}
        adb("shell", "input", "keyevent", "KEYCODE_HOME")
        if old_timeout.isdigit():
            adb("shell", "settings", "put", "system", "screen_off_timeout", old_timeout)
        args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps({key: value for key, value in report.items() if key != "samples"}, indent=2), flush=True)
    return 0 if report["pass"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
