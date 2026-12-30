#!/usr/bin/env bash
set -euo pipefail

if [ "${MODE:-app}" = "tv-player" ]; then
  exec bash .github/scripts/run_tv_player_check.sh
fi

adb install -r apk-out/app-debug.apk

if [ "${ENABLE_ANIMATIONS:-0}" = "1" ]; then
  adb shell settings put global window_animation_scale 1.0
  adb shell settings put global transition_animation_scale 1.0
  adb shell settings put global animator_duration_scale 1.0
fi

if [ "${DEVICE:-tv}" = "tv" ]; then
  export TV_MODE=1
  DEFAULT_STEPS="wait:12|shot:01-home-start|dpad:right|shot:02-top-left-focus|dpad:center|wait:1|shot:03-corner-menu-open|dpad:back|wait:1|dpad:right|shot:04-middle-addons-focus|dpad:right|shot:05-top-right-search-focus|dpad:center|wait:2|shot:06-search-screen|dpad:down|wait:1|shot:07-search-below-input|dpad:up|shot:08-search-menu-focus|dpad:left|shot:09-search-corner-pill|dpad:center|wait:1|dpad:down|dpad:center|wait:2|shot:10-saved-screen|dpad:down|shot:11-saved-tab|dpad:up|dpad:center|wait:1|dpad:down|dpad:center|wait:2|shot:12-settings-hub|dpad:down|shot:13-settings-row|dpad:up|dpad:center|wait:1|dpad:up|dpad:up|dpad:center|wait:2|shot:14-home-return"
else
  export TV_MODE=0
  DEFAULT_STEPS="wait:12|shot:home-1|swipe:up|wait:2|shot:home-2|swipe:up|wait:2|shot:home-3|tap:Search|wait:3|shot:search|tap:Library|wait:2|shot:saved|tap:Settings|wait:2|shot:settings"
fi

STEPS="${USER_STEPS:-$DEFAULT_STEPS}"
python3 .github/scripts/capture_screens.py screenshots "$STEPS"
