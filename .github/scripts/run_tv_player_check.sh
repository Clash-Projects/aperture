#!/usr/bin/env bash
set -euo pipefail

MEDIA_DIR="${MEDIA_DIR:-tv-player-media}"
OUT_DIR="${OUT_DIR:-screenshots}"
PKG="com.aperture.app"
APP_FILES_DIR="/sdcard/Android/data/${PKG}/files"

adb install -r apk-out/app-debug.apk

# Prepare app-scoped directory for sidecar subtitles and optional downloaded AniList trailer.
adb shell "mkdir -p ${APP_FILES_DIR}"

# Copy sample WebVTT subtitle file with app ownership so ExoPlayer/SubtitleParser has zero EACCES errors.
SUB_DEVICE_URL=""
if [ -f "${MEDIA_DIR}/test_subs.vtt" ]; then
  adb push "${MEDIA_DIR}/test_subs.vtt" /data/local/tmp/aperture_test_subs.vtt >/dev/null
  adb shell "chmod 644 /data/local/tmp/aperture_test_subs.vtt && run-as ${PKG} mkdir -p files && run-as ${PKG} cp /data/local/tmp/aperture_test_subs.vtt files/aperture_test_subs.vtt && run-as ${PKG} chmod 644 files/aperture_test_subs.vtt"
  APP_DATA_DIR=$(adb shell "run-as ${PKG} pwd" | tr -d '\r\n')
  SUB_DEVICE_URL="file://${APP_DATA_DIR}/files/aperture_test_subs.vtt"
fi

# Push downloaded AniList trailer if available
LOCAL_TRAILER=$(python3 -c "import json; m=json.load(open('${MEDIA_DIR}/meta.json')); print('1' if m.get('local_trailer_used') else '0')")
if [ "${LOCAL_TRAILER}" = "1" ] && [ -f "${MEDIA_DIR}/trailer.mp4" ]; then
  adb push "${MEDIA_DIR}/trailer.mp4" "${APP_FILES_DIR}/aperture_trailer.mp4" >/dev/null
  VIDEO_DEVICE_URL="file://${APP_FILES_DIR}/aperture_trailer.mp4"
else
  VIDEO_DEVICE_URL=$(python3 -c "import json; print(json.load(open('${MEDIA_DIR}/meta.json'))['video_url'])")
fi

DEEP_LINK=$(VIDEO_DEVICE_URL="${VIDEO_DEVICE_URL}" SUB_DEVICE_URL="${SUB_DEVICE_URL}" MEDIA_DIR="${MEDIA_DIR}" python3 - <<'PY'
import json, os, urllib.parse
meta = json.load(open(os.path.join(os.environ["MEDIA_DIR"], "meta.json")))
params = {
    "url": os.environ["VIDEO_DEVICE_URL"],
    "altUrl": meta.get("alt_url", ""),
    "title": meta.get("title", "AniList Preview"),
    "poster": meta.get("poster", ""),
    "backdrop": meta.get("backdrop", ""),
    "season": "1",
    "episode": "1",
    "episodes": str(meta.get("episodes", 12)),
    "epTitle": "Official Trailer Preview",
    "noAudio": "1",
}
if os.environ.get("SUB_DEVICE_URL"):
    params["subtitle"] = os.environ["SUB_DEVICE_URL"]
print("aperture://debug-play?" + urllib.parse.urlencode(params))
PY
)

echo "Launching TV player with AniList media: ${DEEP_LINK}"

mkdir -p "${OUT_DIR}"
cp "${MEDIA_DIR}/meta.json" "${OUT_DIR}/media-meta.json" || true

# Stream logcat live to disk so we keep every line even if the emulator crashes mid-run.
adb logcat -c
adb logcat -v time "*:W" > "${OUT_DIR}/logcat-live.txt" 2>&1 &
LOGCAT_PID=$!
trap 'kill "${LOGCAT_PID}" 2>/dev/null || true' EXIT

# Launch directly into PlayerScreen via debug-only deep link.
# Quote the URI inside the remote shell string so '&' query separators are NOT interpreted by /system/bin/sh.
adb shell "am start -W -n '${PKG}/.MainActivity' -a android.intent.action.VIEW -d '${DEEP_LINK}'"

export TV_MODE=1
export RECORD_VIDEO="${RECORD_VIDEO:-1}"

DEFAULT_PLAYER_STEPS="wait:5|dpad:up|wait:0.5|dpad:center|wait:0.6|shot:01-paused-play-button|dpad:down|wait:0.5|shot:02-seekbar-focused|dpad:right|wait:0.5|shot:03-seekbar-scrubbed|dpad:down|wait:0.5|shot:04-box-info|dpad:center|wait:0.8|shot:05-panel-info|dpad:back|wait:0.5|dpad:right|wait:0.5|shot:06-box-controls|dpad:center|wait:0.8|shot:07-panel-controls|dpad:back|wait:0.5|dpad:right|wait:0.5|shot:08-box-episodes|dpad:center|wait:0.8|shot:09-panel-episodes|dpad:back|wait:0.5|dpad:up|wait:0.5|dpad:up|wait:0.5|dpad:right|wait:0.5|shot:10-box-subtitles|dpad:center|wait:0.8|shot:11-panel-subtitles|dpad:back|wait:0.5|dpad:right|wait:0.5|shot:12-box-audio|dpad:right|wait:0.5|shot:13-box-quality|dpad:center|wait:0.8|shot:14-panel-quality|dpad:back|wait:0.5|dpad:left|dpad:left|dpad:left|dpad:center|wait:2.5|shot:15-playing-with-subs"
STEPS="${USER_STEPS:-$DEFAULT_PLAYER_STEPS}"

python3 - "${OUT_DIR}" "${STEPS}" <<'PY'
import importlib.util, os, subprocess, sys, time
from pathlib import Path

spec = importlib.util.spec_from_file_location("cap", ".github/scripts/capture_screens.py")
cap = importlib.util.module_from_spec(spec)
spec.loader.exec_module(cap)

out_dir = Path(sys.argv[1])
out_dir.mkdir(parents=True, exist_ok=True)
steps = cap.expand_steps(sys.argv[2])
record_video = os.environ.get("RECORD_VIDEO", "1").lower() in ("1", "true", "yes")
focus_lines = []

rec_proc, rec_path = (None, "/sdcard/aperture-walkthrough.mp4")

def start_delayed_screenrecord():
    global rec_proc
    if not record_video or rec_proc is not None:
        return
    try:
        cap.adb("shell", "rm", "-f", rec_path)
        rec_proc = subprocess.Popen(
            ["adb", "shell", "screenrecord", "--size", "1280x720", "--bit-rate", "1500000", "--time-limit", "90", rec_path],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
    except Exception as exc:
        print(f"::warning::screenrecord failed to start: {exc}", flush=True)

try:
    for idx, step in enumerate(steps):
        print("step", step, flush=True)
        cap.run_step(step, out_dir, True, focus_lines)
        if idx == 0:
            # Start recording only after the player activity has settled so SurfaceFlinger layer stack is valid.
            start_delayed_screenrecord()
        if step.startswith("shot:"):
            png = out_dir / f"{step.split(':', 1)[1]}.png"
            size = png.stat().st_size if png.exists() else 0
            print(f"  saved {png.name} ({size} bytes)", flush=True)
            if size == 0:
                print(f"::warning::{png.name} is 0 bytes! Stopping capture (emulator likely disconnected).", flush=True)
                break
finally:
    if record_video:
        cap.stop_screenrecord(rec_proc, rec_path, out_dir)

if focus_lines:
    (out_dir / "focus-report.txt").write_text("\n".join(focus_lines) + "\n", encoding="utf-8")

try:
    (out_dir / "logcat.txt").write_text(cap.adb("logcat", "-d", "-v", "time", "*:W", timeout=30), encoding="utf-8")
except Exception as exc:
    print(f"::warning::logcat capture failed: {exc}", flush=True)
try:
    crash_log = cap.adb("logcat", "-d", "-b", "crash", timeout=20)
    if crash_log.strip():
        (out_dir / "crash.txt").write_text(crash_log, encoding="utf-8")
    if "FATAL EXCEPTION" in crash_log:
        raise SystemExit("the app crashed during TV player check, see crash.txt and logcat.txt")
except SystemExit:
    raise
except Exception as exc:
    print(f"::warning::crash log capture failed: {exc}", flush=True)
PY
