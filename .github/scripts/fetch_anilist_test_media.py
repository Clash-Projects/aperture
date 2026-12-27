#!/usr/bin/env python3
"""Fetches AniList anime metadata & trailer info and writes test media config for TV player CI checks.

Optionally tries yt-dlp to download the AniList trailer MP4 (without bypassing any bot gates),
falling back cleanly to a reliable public HTTPS sample MP4 + HLS stream when unavailable.
"""
import json
import os
import shutil
import subprocess
import sys
import urllib.error
import urllib.request
from pathlib import Path

ANILIST_GQL_URL = "https://graphql.anilist.co"
DEFAULT_ANILIST_ID = 154587  # Frieren: Beyond Journey's End
# Use baseline 512x288 & 848x480 HLS variants so headless SwiftShader TV emulator decodes cleanly without OOM/crashes.
FALLBACK_MP4_URL = "https://test-streams.mux.dev/x36xhzz/url_4/193039199_mp4_h264_aac_7.m3u8"
FALLBACK_HLS_URL = "https://test-streams.mux.dev/x36xhzz/url_6/193039199_mp4_h264_aac_hq_7.m3u8"

QUERY = """
query ($id: Int) {
  Media(id: $id, type: ANIME) {
    id
    title {
      english
      romaji
    }
    episodes
    bannerImage
    coverImage {
      extraLarge
      large
    }
    trailer {
      id
      site
    }
  }
}
"""


def fetch_anilist_media(anilist_id: int) -> dict:
    payload = json.dumps({"query": QUERY, "variables": {"id": anilist_id}}).encode("utf-8")
    req = urllib.request.Request(
        ANILIST_GQL_URL,
        data=payload,
        headers={
            "Content-Type": "application/json",
            "Accept": "application/json",
            "User-Agent": "Aperture-TV-Player-CI/1.0",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            media = (data.get("data") or {}).get("Media") or {}
            if media:
                return media
    except (urllib.error.URLError, TimeoutError, json.JSONDecodeError) as exc:
        print(f"::warning::AniList fetch failed ({exc}); using fallback metadata.", flush=True)

    return {
        "id": anilist_id,
        "title": {"english": "Frieren: Beyond Journey's End", "romaji": "Sousou no Frieren"},
        "episodes": 28,
        "bannerImage": "",
        "coverImage": {"extraLarge": "", "large": ""},
        "trailer": None,
    }


def try_download_trailer(trailer: dict | None, out_mp4: Path) -> bool:
    if not trailer:
        return False
    site = (trailer.get("site") or "").lower()
    tid = (trailer.get("id") or "").strip()
    if site != "youtube" or not tid:
        return False
    if not shutil.which("yt-dlp"):
        print("yt-dlp not installed; skipping trailer download.", flush=True)
        return False

    yt_url = f"https://www.youtube.com/watch?v={tid}"
    print(f"Attempting AniList trailer download: {yt_url}", flush=True)
    cmd = ["yt-dlp", "--no-playlist", "--max-filesize", "60M"]
    if shutil.which("node"):
        cmd += ["--js-runtimes", "node"]
    cmd += [
        "-f", "best[ext=mp4][vcodec^=avc1][height<=720]/best[ext=mp4][height<=720]/best[ext=mp4]",
        "-o", str(out_mp4),
        yt_url,
    ]
    try:
        result = subprocess.run(
            cmd,
            capture_output=True,
            text=True,
            timeout=45,
        )
        if result.returncode == 0 and out_mp4.is_file() and out_mp4.stat().st_size > 100_000:
            print(f"Downloaded AniList trailer ({out_mp4.stat().st_size // 1024} KB)", flush=True)
            return True
        snippet = (result.stderr or result.stdout or "").strip().splitlines()[-3:]
        print(f"::warning::Trailer download skipped/unavailable ({' | '.join(snippet)}); using public HTTPS sample.", flush=True)
    except subprocess.TimeoutExpired:
        print("::warning::Trailer download timed out; using public HTTPS sample.", flush=True)
    return False


def write_sample_vtt(out_vtt: Path, title: str) -> None:
    content = f"""WEBVTT

00:00:00.500 --> 00:00:06.000
Now playing: {title}

00:00:06.200 --> 00:00:13.000
Aperture TV Player — Subtitle preview line check.

00:00:13.200 --> 00:00:22.000
Testing spacing above the 3+3 circle controls dock.

00:00:22.200 --> 00:00:35.000
Smooth anti-banding scrim and outline-free focus glow.

00:00:35.200 --> 00:01:30.000
Playback continues smoothly on Android TV.
"""
    out_vtt.write_text(content, encoding="utf-8")


def main() -> None:
    out_dir = Path(sys.argv[1] if len(sys.argv) > 1 else "tv-player-media")
    out_dir.mkdir(parents=True, exist_ok=True)

    raw_id = os.environ.get("ANILIST_ID", "").strip()
    anilist_id = int(raw_id) if raw_id.isdigit() else DEFAULT_ANILIST_ID
    override_url = os.environ.get("VIDEO_URL", "").strip()
    use_trailer = os.environ.get("USE_ANILIST_TRAILER", "1").lower() in ("1", "true", "yes")

    media = fetch_anilist_media(anilist_id)
    titles = media.get("title") or {}
    title = titles.get("english") or titles.get("romaji") or "AniList Anime Preview"
    poster = (media.get("coverImage") or {}).get("extraLarge") or (media.get("coverImage") or {}).get("large") or ""
    backdrop = media.get("bannerImage") or poster
    episodes = int(media.get("episodes") or 12)
    trailer = media.get("trailer")

    local_mp4 = out_dir / "trailer.mp4"
    video_source = "fallback_https"
    video_url = override_url or FALLBACK_MP4_URL
    local_trailer_used = False

    if override_url:
        video_source = "custom_url"
    elif use_trailer and try_download_trailer(trailer, local_mp4):
        video_source = "anilist_trailer_local"
        local_trailer_used = True

    vtt_path = out_dir / "test_subs.vtt"
    write_sample_vtt(vtt_path, title)

    meta = {
        "anilist_id": media.get("id", anilist_id),
        "title": title,
        "poster": poster,
        "backdrop": backdrop,
        "episodes": min(max(episodes, 3), 24),
        "trailer": trailer,
        "video_source": video_source,
        "video_url": video_url,
        "alt_url": FALLBACK_HLS_URL,
        "local_trailer_used": local_trailer_used,
        "local_trailer_path": str(local_mp4) if local_trailer_used else "",
        "vtt_path": str(vtt_path),
    }
    meta_path = out_dir / "meta.json"
    meta_path.write_text(json.dumps(meta, indent=2), encoding="utf-8")
    print(f"Prepared TV player test media: title='{title}' source={video_source}", flush=True)


if __name__ == "__main__":
    main()
