"""Drives the installed debug app over adb and saves screenshots.

Usage: capture_screens.py OUT_DIR "STEP|STEP|..."
Steps: shot:NAME  tap:LABEL  tapxy:X,Y (percent)  text:WORDS  key:CODE  swipe:up|down|left|right  wait:SECONDS  back
LABEL matches visible text or a content description: exact match first, then "contains".
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.aperture.app"


def adb(*args, binary=False):
    result = subprocess.run(["adb", *args], capture_output=True, timeout=60)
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


def screen_size():
    width, height = re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1]
    return int(width), int(height)


def tap(label):
    for _ in range(3):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        dump = adb("exec-out", "cat", "/sdcard/ui.xml")
        center = find_center(dump, label) if dump.startswith("<?xml") else None
        if center:
            adb("shell", "input", "tap", str(center[0]), str(center[1]))
            return True
        time.sleep(2)
    return False


def run_step(step, out_dir):
    action, _, value = step.partition(":")
    width, height = screen_size()
    if action == "shot":
        (out_dir / f"{value}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))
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
    time.sleep(1)


def main():
    out_dir = Path(sys.argv[1])
    out_dir.mkdir(parents=True, exist_ok=True)
    adb("logcat", "-c")
    adb("shell", "monkey", "-p", PACKAGE, "-c", "android.intent.category.LAUNCHER", "1")
    for step in sys.argv[2].split("|"):
        print("step", step, flush=True)
        run_step(step.strip(), out_dir)
    (out_dir / "logcat.txt").write_text(adb("logcat", "-d", "-v", "time", "*:W"), encoding="utf-8")
    if "FATAL EXCEPTION" in adb("logcat", "-d", "-b", "crash"):
        raise SystemExit("the app crashed, see logcat.txt")


if __name__ == "__main__":
    main()
