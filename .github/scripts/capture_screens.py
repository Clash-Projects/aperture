"""Drives the installed debug app over adb, saves screenshots, UI focus dumps, and optional MP4 video.

Usage: capture_screens.py OUT_DIR "STEP|STEP|..."
Steps:
  shot:NAME                Save NAME.png (and NAME.xml + focus summary when TV_MODE=1)
  dpad:up|down|left|right|center|back|menu|info|playpause|rewind|ff
  key:CODE                 Raw Android keyevent code
  repeat:N:STEP            Repeat a step N times (e.g. repeat:3:dpad:down)
  tap:LABEL                Tap first node matching text or content-desc
  tapxy:X,Y                Tap percent coordinates
  text:WORDS               Input text
  swipe:up|down|left|right Swipe gesture
  wait:SECONDS             Sleep
  back                     KEYCODE_BACK (4)

Env vars:
  TV_MODE=1                Launch via LEANBACK_LAUNCHER and dump UI focus XML per shot
  RECORD_VIDEO=1           Record walkthrough.mp4 via adb screenrecord
"""
import os
import re
import signal
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.aperture.app"

DPAD_KEYS = {
    "up": "19",
    "down": "20",
    "left": "21",
    "right": "22",
    "center": "23",
    "ok": "23",
    "enter": "66",
    "back": "4",
    "menu": "82",
    "home": "3",
    "info": "165",
    "playpause": "85",
    "play": "126",
    "pause": "127",
    "rewind": "89",
    "ff": "90",
    "fastforward": "90",
    "tab": "61",
}


def adb(*args, binary=False, timeout=60):
    result = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    return result.stdout if binary else result.stdout.decode(errors="replace")


def find_center(xml_text, label):
    """Center of the first node whose text or description matches label, or None."""
    wanted = label.lower()
    partial = None
    for node in ET.fromstring(xml_text).iter("node"):
        values = [node.get("text", "").lower(), node.get("content-desc", "").lower()]
        bounds = [int(n) for n in re.findall(r"-?\d+", node.get("bounds", ""))]
        if len(bounds) != 4 or bounds[0] == bounds[2] or bounds[1] == bounds[3]:
            continue
        center = ((bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
        if wanted in values:
            return center
        if partial is None and any(wanted in value for value in values):
            partial = center
    return partial


def find_focused_node(xml_text):
    """Returns a concise description dict of the focused node, or None."""
    try:
        root = ET.fromstring(xml_text)
    except ET.ParseError:
        return None
    for node in root.iter("node"):
        if node.get("focused") == "true":
            return {
                "text": node.get("text", ""),
                "desc": node.get("content-desc", ""),
                "cls": node.get("class", "").rsplit(".", 1)[-1],
                "res": node.get("resource-id", ""),
                "bounds": node.get("bounds", ""),
                "clickable": node.get("clickable", ""),
            }
    return None


def format_focus_line(name, focused):
    if not focused:
        return f"[{name}] NO_FOCUS"
    label = focused["text"] or focused["desc"] or focused["res"] or "<unlabeled>"
    return f"[{name}] {focused['cls']} '{label}' bounds={focused['bounds']} clickable={focused['clickable']}"


def expand_steps(raw_steps):
    """Expands pipe-separated steps including repeat:N:STEP."""
    expanded = []
    for raw in raw_steps.split("|"):
        step = raw.strip()
        if not step:
            continue
        if step.startswith("repeat:"):
            parts = step.split(":", 2)
            if len(parts) != 3:
                raise SystemExit(f"invalid repeat step: {step}")
            count = int(parts[1])
            inner = parts[2].strip()
            expanded.extend([inner] * count)
        else:
            expanded.append(step)
    return expanded


def screen_size():
    matches = re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))
    if not matches:
        return 1920, 1080
    width, height = matches[-1]
    return int(width), int(height)


def dump_ui_xml():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    dump = adb("exec-out", "cat", "/sdcard/ui.xml")
    return dump if dump.startswith("<?xml") else ""


def tap(label):
    for _ in range(3):
        dump = dump_ui_xml()
        center = find_center(dump, label) if dump else None
        if center:
            adb("shell", "input", "tap", str(center[0]), str(center[1]))
            return True
        time.sleep(2)
    return False


def launch_app(tv_mode):
    if tv_mode:
        # Resolve exact LEANBACK_LAUNCHER activity if available; fallback to LAUNCHER.
        out = adb("shell", "cmd", "package", "resolve-activity", "--brief", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LEANBACK_LAUNCHER", PACKAGE)
        lines = [line.strip() for line in out.splitlines() if "/" in line and not line.startswith("No activity")]
        if lines:
            adb("shell", "am", "start", "-n", lines[-1])
            return
        adb("shell", "monkey", "-p", PACKAGE, "-c", "android.intent.category.LEANBACK_LAUNCHER", "1")
        return
    adb("shell", "monkey", "-p", PACKAGE, "-c", "android.intent.category.LAUNCHER", "1")


def start_screenrecord():
    remote_path = "/sdcard/aperture-walkthrough.mp4"
    adb("shell", "rm", "-f", remote_path)
    proc = subprocess.Popen(
        ["adb", "shell", "screenrecord", "--bit-rate", "4000000", "--time-limit", "170", remote_path],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )
    return proc, remote_path


def stop_screenrecord(proc, remote_path, out_dir):
    if proc is None:
        return
    try:
        # Stop screenrecord cleanly inside the device so the MP4 moov atom is written.
        adb("shell", "pkill", "-2", "screenrecord", timeout=15)
        proc.wait(timeout=15)
    except Exception:
        try:
            proc.send_signal(signal.SIGINT)
            proc.wait(timeout=5)
        except Exception:
            proc.kill()
    time.sleep(2)
    mp4_bytes = adb("exec-out", "cat", remote_path, binary=True, timeout=120)
    if mp4_bytes and len(mp4_bytes) > 1024:
        (out_dir / "walkthrough.mp4").write_bytes(mp4_bytes)
        print(f"saved walkthrough.mp4 ({len(mp4_bytes) // 1024} KB)", flush=True)
    else:
        print("::warning::walkthrough.mp4 was empty or unavailable", flush=True)


def run_step(step, out_dir, tv_mode, focus_lines):
    action, _, value = step.partition(":")
    width, height = screen_size()
    if action == "shot":
        (out_dir / f"{value}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))
        if tv_mode:
            dump = dump_ui_xml()
            if dump:
                (out_dir / f"{value}.xml").write_text(dump, encoding="utf-8")
                focused = find_focused_node(dump)
                line = format_focus_line(value, focused)
                focus_lines.append(line)
                print(f"focus {line}", flush=True)
                if focused is None:
                    print(f"::warning::no focused node at shot '{value}'", flush=True)
            else:
                focus_lines.append(f"[{value}] XML_DUMP_FAILED")
    elif action == "dpad":
        code = DPAD_KEYS.get(value.lower())
        if not code:
            raise SystemExit(f"unknown dpad direction: {value}")
        adb("shell", "input", "keyevent", code)
    elif action == "tap":
        if not tap(value):
            print(f"::warning::no element labelled '{value}'")
    elif action == "tapxy":
        x, y = (float(n) for n in value.split(","))
        adb("shell", "input", "tap", str(int(width * x / 100)), str(int(height * y / 100)))
    elif action == "text":
        adb("shell", "input", "text", value.replace(" ", "%s"))
    elif action == "key":
        adb("shell", "input", "keyevent", value)
    elif action == "back":
        adb("shell", "input", "keyevent", "4")
    elif action == "wait":
        time.sleep(float(value))
    elif action == "swipe":
        moves = {"up": (50, 75, 50, 30), "down": (50, 30, 50, 75), "left": (85, 50, 15, 50), "right": (15, 50, 85, 50)}
        x1, y1, x2, y2 = moves[value]
        points = [width * x1 // 100, height * y1 // 100, width * x2 // 100, height * y2 // 100]
        adb("shell", "input", "swipe", *map(str, points), "350")
    else:
        raise SystemExit(f"unknown step: {step}")
    time.sleep(0.8 if tv_mode else 1.0)


def main():
    out_dir = Path(sys.argv[1])
    out_dir.mkdir(parents=True, exist_ok=True)
    tv_mode = os.environ.get("TV_MODE", "").lower() in ("1", "true", "yes")
    record_video = os.environ.get("RECORD_VIDEO", "").lower() in ("1", "true", "yes")
    focus_lines = []

    adb("logcat", "-c")
    launch_app(tv_mode)

    rec_proc, rec_path = (None, "")
    if record_video:
        try:
            rec_proc, rec_path = start_screenrecord()
        except Exception as exc:
            print(f"::warning::failed to start screenrecord: {exc}", flush=True)

    try:
        for step in expand_steps(sys.argv[2]):
            print("step", step, flush=True)
            run_step(step, out_dir, tv_mode, focus_lines)
    finally:
        if record_video:
            stop_screenrecord(rec_proc, rec_path, out_dir)

    if focus_lines:
        (out_dir / "focus-report.txt").write_text("\n".join(focus_lines) + "\n", encoding="utf-8")

    (out_dir / "logcat.txt").write_text(adb("logcat", "-d", "-v", "time", "*:W"), encoding="utf-8")
    crash_log = adb("logcat", "-d", "-b", "crash")
    if crash_log.strip():
        (out_dir / "crash.txt").write_text(crash_log, encoding="utf-8")
    if "FATAL EXCEPTION" in crash_log:
        raise SystemExit("the app crashed, see crash.txt and logcat.txt")


if __name__ == "__main__":
    main()
