"""A @EsseaDeirih YouTube-csatorna dunaújvárosi nótafelvételeinek feldolgozása:
2-menetes EBU R128 hangerő-normalizálás (-12 LUFS, -1.0 dBTP), 24 kbps mono Opus
(.ogg) kódolás az app/src/main/assets/audio/ mappába, valamint a
tools/_work/recordings.json frissítése szigorúan dunaújvárosi verzióként.

Futtatás:
  python tools/import_dunaujvaros_yt.py [--download] [--force]
"""
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import imageio_ffmpeg

sys.stdout.reconfigure(encoding="utf-8")

ROOT = Path(__file__).resolve().parent.parent
WORK = ROOT / "tools" / "_work"
YT_DIR = WORK / "yt_dunaujvaros"
ASSET_AUDIO = ROOT / "app" / "src" / "main" / "assets" / "audio"
FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()

CHANNEL_URL = "https://www.youtube.com/@EsseaDeirih/videos"
TARGET_I = -12.0
TARGET_TP = -1.0
TARGET_LRA = 11.0
BITRATE = "24k"
FRAME_DURATION = "40"

# Videó ID -> pontos dalcím a katalógusban (dalszöveg alapján ellenőrizve)
VIDEO_SONG_TITLES = {
    "0IfJheivwyI": "Öntésznóta",
    "1fVZK0z5xeQ": "Szép az ifjúság",
    "2z1nABwvyCQ": "Gaudeamus",
    "3JL6OJsA2rg": "Kohász Himnusz",
    "4gmnv6txZl4": "Aki bányász akar lenni",
    "4z_-VAqlLb0": "Mily merengőn cseng",
    "5bzZEXf1xU4": "Praeses dala",
    "8xjjExUwECo": "Sza-sza-szakestély",
    "acwWIqk3IMc": "Barlangász Nóta",
    "dffarCl0ljA": "Szép kis város Selmecbánya",
    "DQ7Tv5u8VNI": "Hej kocsmáros!",
    "eifm619GZhY": "Ah! Szegény jó anyám",
    "eYKCYPC1bmY": "Tavaszi szél",
    "FtKAjCnk918": "A mi várunk",
    "glZeq3vUPJo": "Azt mondják, hogy nem merek",
    "GNdTxj8_MUI": "Krampampuli",
    "gRl4EMSu50o": "Ez, ez, ez…",
    "iDB_8hZGKfo": "A borosüveghez",
    "Iq6Uu0KstJU": "Műszaki Menedzser Himnusz",
    "jL_EcOH6W_4": "A korhely halála",
    "k3jOnp9TOv0": "Búcsú",
    "l46C4Vy0G8Q": "Bölcsész Himnusz (dunaújvárosi)",
    "l4RlmDI72xE": "A vén korhely",
    "nh7X_57eMsY": "Vendégköszöntő",
    "O2eHxtcu_n4": "Gyűrűavató dal",
    "Px0XWhtzS7E": "Gépész Himnusz (dunaújvárosi)",
    "qmDjEGpsV3s": "General Poppenheimer",
    "rg7eZMJS0Rg": "Fényesebb a nap sugára",
    "s0km2Zo7QYU": "Úgy élek, mint egy schlendrián",
    "sBX8y8NnyD0": "A búcsúd kezdődik",
    "UOTCAK1xQoU": "Szervező Himnusz",
    "y8K4j0EEp5M": "Az erdésznek jól megy dolga",
    "zGwYBBu2Fo4": "Heidelbergi nóta",
    "zYx82o7pM9g": "Dal az Elnökhöz",
}


def probe_duration(path: Path) -> float:
    r = subprocess.run([FFMPEG, "-hide_banner", "-i", str(path)], capture_output=True, text=True,
                       encoding="utf-8", errors="replace")
    m = re.search(r"Duration: (\d+):(\d+):(\d+\.\d+)", r.stderr)
    if not m:
        return 0.0
    h, mi, s = m.groups()
    return int(h) * 3600 + int(mi) * 60 + float(s)


def measure_loudness(src: Path):
    af = f"loudnorm=I={TARGET_I}:TP={TARGET_TP}:LRA={TARGET_LRA}:print_format=json"
    r = subprocess.run(
        [FFMPEG, "-hide_banner", "-i", str(src), "-vn", "-ac", "1", "-af", af, "-f", "null", "-"],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    )
    m = re.search(r"\{[^{}]+\}", r.stderr, re.S)
    if not m:
        return None
    data = json.loads(m.group(0))
    if any(str(data.get(k, "")).lower() in ("-inf", "inf", "nan", "")
           for k in ("input_i", "input_tp", "input_lra", "input_thresh", "target_offset")):
        return None
    return data


def convert_track(args_tuple):
    vid, src, title, force = args_tuple
    origin = f"yt_dunaujvaros/{vid}"
    rid = hashlib.sha1(origin.encode("utf-8")).hexdigest()[:12]
    out = ASSET_AUDIO / f"{rid}.ogg"
    if force or not out.exists() or out.stat().st_size == 0:
        tmp = out.with_suffix(".tmp.ogg")
        stats = measure_loudness(src)
        if stats:
            af = (
                f"loudnorm=I={TARGET_I}:TP={TARGET_TP}:LRA={TARGET_LRA}:"
                f"measured_I={stats['input_i']}:measured_TP={stats['input_tp']}:"
                f"measured_LRA={stats['input_lra']}:measured_thresh={stats['input_thresh']}:"
                f"offset={stats['target_offset']}:linear=true"
            )
        else:
            af = f"loudnorm=I={TARGET_I}:TP={TARGET_TP}:LRA={TARGET_LRA}"
        r = subprocess.run(
            [FFMPEG, "-y", "-hide_banner", "-loglevel", "error", "-i", str(src),
             "-vn", "-map_metadata", "-1", "-ar", "48000", "-ac", "1", "-af", af,
             "-c:a", "libopus", "-b:a", BITRATE, "-vbr", "on",
             "-compression_level", "10", "-frame_duration", FRAME_DURATION,
             "-application", "audio", str(tmp)],
            capture_output=True, text=True, encoding="utf-8", errors="replace",
        )
        if r.returncode != 0:
            if tmp.exists():
                tmp.unlink()
            raise RuntimeError(f"FFmpeg hiba ({vid}): {r.stderr[-300:]}")
        os.replace(tmp, out)
    dur = round(probe_duration(out), 1)
    return {
        "id": rid,
        "file": f"audio/{rid}.ogg",
        "title": title,
        "album": "Dunaújvárosi verzió",
        "artist": "Dunaújváros",
        "duration": dur,
        "origin": origin,
        "srcSize": src.stat().st_size,
    }


def main():
    parser = argparse.ArgumentParser(description="Dunaújvárosi YouTube-felvételek importálása")
    parser.add_argument("--download", action="store_true", help="Letöltés yt-dlp segítségével")
    parser.add_argument("--force", action="store_true", help="Minden fájl újrakonvertálása")
    args = parser.parse_args()

    YT_DIR.mkdir(parents=True, exist_ok=True)
    ASSET_AUDIO.mkdir(parents=True, exist_ok=True)

    if args.download:
        subprocess.run(
            ["yt-dlp", "-f", "bestaudio/best", "--write-info-json", "--no-overwrites",
             "-o", str(YT_DIR / "%(id)s.%(ext)s"), CHANNEL_URL],
            check=True,
        )

    jobs = []
    for p in sorted(YT_DIR.glob("*.info.json")):
        d = json.loads(p.read_text(encoding="utf-8"))
        if d.get("_type") == "playlist":
            continue
        vid = d["id"]
        audio_files = [f for f in YT_DIR.glob(f"{vid}.*") if not f.name.endswith(".info.json")]
        if not audio_files:
            raise FileNotFoundError(f"Hiányzó hangfájl: {vid}")
        title = VIDEO_SONG_TITLES.get(vid, d["title"])
        jobs.append((vid, audio_files[0], title, args.force))

    print(f"{len(jobs)} dunaújvárosi felvétel normalizálása és Opus kódolása ({TARGET_I} LUFS, {BITRATE})…")
    with ThreadPoolExecutor(max_workers=max(2, (os.cpu_count() or 4) - 1)) as ex:
        added = list(ex.map(convert_track, jobs))

    rec_path = WORK / "recordings.json"
    recs = json.loads(rec_path.read_text(encoding="utf-8"))
    recs = [x for x in recs if not str(x.get("origin", "")).startswith("yt_dunaujvaros/")]
    recs.extend(added)
    rec_path.write_text(json.dumps(recs, ensure_ascii=False, indent=1), encoding="utf-8")

    tot_kb = sum((ASSET_AUDIO / x["file"].split("/")[-1]).stat().st_size for x in added) / 1024
    tot_min = sum(x["duration"] for x in added) / 60
    print(f"Kész: {len(added)} dunaújvárosi felvétel hozzáadva ({tot_min:.1f} perc, {tot_kb/1024:.2f} MB)")


if __name__ == "__main__":
    main()
