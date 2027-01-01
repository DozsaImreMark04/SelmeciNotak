"""Online forrásból származó nótafelvételek (YouTube és Annavölgy) feldolgozása:
2-menetes EBU R128 hangerő-normalizálás (-12 LUFS, -1.0 dBTP), 24 kbps mono Opus
(.ogg) kódolás az app/src/main/assets/audio/ mappába, valamint a
tools/_work/recordings.json frissítése.

Futtatás:
  python tools/import_online_songs.py [--download] [--force]
"""
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import imageio_ffmpeg

sys.stdout.reconfigure(encoding="utf-8")

ROOT = Path(__file__).resolve().parent.parent
WORK = ROOT / "tools" / "_work"
ONLINE_DIR = WORK / "online_import"
ASSET_AUDIO = ROOT / "app" / "src" / "main" / "assets" / "audio"
FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()

TARGET_I = -12.0
TARGET_TP = -1.0
TARGET_LRA = 11.0
BITRATE = "24k"
FRAME_DURATION = "40"

# Online felvételek definíciói (songTitle = pontos dalcím a katalógusban)
ONLINE_TRACKS = [
    {
        "key": "yt_Tk3FsVRi1G4",
        "kind": "youtube",
        "videoId": "Tk3FsVRi1G4",
        "songTitle": "Földmérők vagyunk mi…",
        "title": "Földmérők vagyunk mi…",
        "artist": "Leel-Őssy Dániel",
        "album": "Selmec Nótagyűjtemény (1994-es GEO-változat)",
    },
    {
        "key": "yt_E2dFHs07QpU",
        "kind": "youtube",
        "videoId": "E2dFHs07QpU",
        "songTitle": "Nem ütik a jogászt agyon",
        "title": "Nem ütik a jogászt agyon",
        "artist": "MIJOG – „Vasból-vagyon” jogász-férfikar",
        "album": "Mert a jogász vasból vagyon… (2019)",
    },
    {
        "key": "yt_Gww1y_YyE3M",
        "kind": "youtube",
        "videoId": "Gww1y_YyE3M",
        "songTitle": "Nem ütik a jogászt agyon",
        "title": "Nem ütik a jogászt agyon",
        "artist": "Szólista és cigányzenekar",
        "album": "Hagyományos jogásznóta",
    },
    {
        "key": "yt_54D6tkWIXN0",
        "kind": "youtube",
        "videoId": "54D6tkWIXN0",
        "songTitle": "Az avasi bujdosó pohár dala",
        "title": "Az avasi bujdosó pohár dala",
        "artist": "Miskolczi Pincék Asztaltársasága",
        "album": "Élő felvétel (Miskolc, 2016)",
    },
    {
        "key": "annavolgy_szervuszte",
        "kind": "direct",
        "url": "https://www.annavolgy.hu/banyaszat/dalok/szervuszte/szervuszte.mp3",
        "filename": "annavolgy_szervuszte.mp3",
        "songTitle": "Szervusz, te bányász testvér",
        "title": "Szervusz, te bányász testvér",
        "artist": "Rozmaringos Bányász Egylet",
        "album": "Annavölgyi Bányászdalok",
    },
    {
        "key": "yt_jAB8G2XKdLA",
        "kind": "youtube",
        "videoId": "jAB8G2XKdLA",
        "songTitle": "Olajbányász induló",
        "title": "Dübörög a föld (Olajbányász induló)",
        "artist": "Tiszaföldvári Kórus & Alföldi Olajbányász Fúvószenekar",
        "album": "Vezényel: Varga „Kakas” Gábor",
    },
    {
        "key": "yt_kB5nlUgPXeo",
        "kind": "youtube",
        "videoId": "kB5nlUgPXeo",
        "songTitle": "Zöldüljön a fenyőnk",
        "title": "Es grüne die Tanne",
        "artist": "Clausthaler Studentenchor",
        "album": "Eredeti német dallam",
    },
    {
        "key": "yt_4g430Kx06VY",
        "kind": "youtube",
        "videoId": "4g430Kx06VY",
        "songTitle": "Az orvos tanácsa",
        "title": "Einst hat mir mein Leibarzt geboten",
        "artist": "Harry Steier & Quartett (1929)",
        "album": "Eredeti német dallam",
    },
    {
        "key": "yt_guD3Wra5EOY",
        "kind": "youtube",
        "videoId": "guD3Wra5EOY",
        "songTitle": "Az orvos tanácsa",
        "title": "Einst hat mir mein Leibarzt geboten",
        "artist": "Cooper Joseph Kendall & Semyon Berezin",
        "album": "Eredeti német dallam",
    },
    {
        "key": "yt_y3-KjxlCi1M",
        "kind": "youtube",
        "videoId": "y3-KjxlCi1M",
        "songTitle": "Mit keres a vadász…",
        "title": "Der Jäger (Was sucht denn der Jäger)",
        "artist": "Fritz Wunderlich",
        "album": "Eredeti német dallam (Schubert)",
    },
    {
        "key": "yt_gX5Sozjuha4",
        "kind": "youtube",
        "videoId": "gX5Sozjuha4",
        "songTitle": "Téged, óh te szép erdő…",
        "title": "Wer hat dich, du schöner Wald",
        "artist": "Der Montanara Chor",
        "album": "Eredeti német dallam (Mendelssohn)",
    },
    {
        "key": "yt_zDI9RilgTog",
        "kind": "youtube",
        "videoId": "zDI9RilgTog",
        "songTitle": "Most Ádámra egy kupát!",
        "title": "Adams skål, vår gamla far! (Fredmans sång nr 43)",
        "artist": "Lena Lövdahl & Gertrud Stenung",
        "album": "Eredeti svéd dallam (C. M. Bellman)",
    },
]


def probe_duration(path: Path) -> float:
    r = subprocess.run(
        [FFMPEG, "-hide_banner", "-i", str(path)],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    )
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
    if any(
        str(data.get(k, "")).lower() in ("-inf", "inf", "nan", "")
        for k in ("input_i", "input_tp", "input_lra", "input_thresh", "target_offset")
    ):
        return None
    return data


def find_source_file(track: dict) -> Path:
    if track["kind"] == "direct":
        p = ONLINE_DIR / track["filename"]
        if not p.exists():
            raise FileNotFoundError(f"Hiányzó hangfájl: {p}")
        return p
    vid = track["videoId"]
    candidates = [
        f for f in sorted(ONLINE_DIR.glob(f"{vid}.*"))
        if not f.name.endswith(".info.json")
    ]
    if not candidates:
        raise FileNotFoundError(f"Hiányzó YouTube hangfájl: {vid}")
    return candidates[0]


def download_sources():
    ONLINE_DIR.mkdir(parents=True, exist_ok=True)
    yt_urls = []
    for t in ONLINE_TRACKS:
        if t["kind"] == "direct":
            dest = ONLINE_DIR / t["filename"]
            if not dest.exists() or dest.stat().st_size == 0:
                req = urllib.request.Request(t["url"], headers={"User-Agent": "Mozilla/5.0"})
                with urllib.request.urlopen(req, timeout=30) as resp:
                    dest.write_bytes(resp.read())
        else:
            vid = t["videoId"]
            existing = [
                f for f in ONLINE_DIR.glob(f"{vid}.*")
                if not f.name.endswith(".info.json")
            ]
            if not existing:
                yt_urls.append(f"https://www.youtube.com/watch?v={vid}")
    if yt_urls:
        subprocess.run(
            [
                sys.executable, "-m", "yt_dlp",
                "-f", "bestaudio/best",
                "--write-info-json",
                "--no-overwrites",
                "-o", str(ONLINE_DIR / "%(id)s.%(ext)s"),
                *yt_urls,
            ],
            check=True,
        )


def convert_track(args_tuple):
    track, force = args_tuple
    src = find_source_file(track)
    origin = f"online/{track['key']}"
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
            [
                FFMPEG, "-y", "-hide_banner", "-loglevel", "error", "-i", str(src),
                "-vn", "-map_metadata", "-1", "-ar", "48000", "-ac", "1", "-af", af,
                "-c:a", "libopus", "-b:a", BITRATE, "-vbr", "on",
                "-compression_level", "10", "-frame_duration", FRAME_DURATION,
                "-application", "audio", str(tmp),
            ],
            capture_output=True, text=True, encoding="utf-8", errors="replace",
        )
        if r.returncode != 0:
            if tmp.exists():
                tmp.unlink()
            raise RuntimeError(f"FFmpeg hiba ({track['key']}): {r.stderr[-300:]}")
        os.replace(tmp, out)
    dur = round(probe_duration(out), 1)
    size_kb = out.stat().st_size / 1024
    print(f"  OK: {track['songTitle']:30s} | {track['artist'][:28]:28s} -> {out.name} ({dur:5.1f}s, {size_kb:5.1f} KB)")
    return {
        "id": rid,
        "file": f"audio/{rid}.ogg",
        "songTitle": track["songTitle"],
        "title": track["title"],
        "album": track["album"],
        "artist": track["artist"],
        "duration": dur,
        "origin": origin,
        "srcSize": src.stat().st_size,
    }


def main():
    parser = argparse.ArgumentParser(description="Online forrású nótafelvételek importálása")
    parser.add_argument("--download", action="store_true", help="Hiányzó forrásfájlok letöltése")
    parser.add_argument("--force", action="store_true", help="Minden fájl újrakonvertálása")
    args = parser.parse_args()

    ONLINE_DIR.mkdir(parents=True, exist_ok=True)
    ASSET_AUDIO.mkdir(parents=True, exist_ok=True)

    if args.download:
        download_sources()

    print(f"{len(ONLINE_TRACKS)} online felvétel normalizálása és Opus kódolása ({TARGET_I} LUFS, {BITRATE})…")
    with ThreadPoolExecutor(max_workers=max(2, (os.cpu_count() or 4) - 1)) as ex:
        added = list(ex.map(convert_track, [(t, args.force) for t in ONLINE_TRACKS]))

    rec_path = WORK / "recordings.json"
    recs = json.loads(rec_path.read_text(encoding="utf-8"))
    recs = [x for x in recs if not str(x.get("origin", "")).startswith("online/")]
    recs.extend(added)
    rec_path.write_text(json.dumps(recs, ensure_ascii=False, indent=1), encoding="utf-8")

    tot_kb = sum((ASSET_AUDIO / x["file"].split("/")[-1]).stat().st_size for x in added) / 1024
    tot_min = sum(x["duration"] for x in added) / 60
    print(f"Kész: {len(added)} online felvétel hozzáadva ({tot_min:.1f} perc, {tot_kb/1024:.2f} MB)")


if __name__ == "__main__":
    main()
