"""MuseScore Studio 4 segítségével WAV dallamokat generál a tools/musicxml/*.musicxml
kottákból, 2-menetes EBU R128 normalizálással (-12 LUFS, -1.0 dBTP) 24 kbps mono Opus
(.ogg) formátumba tömöríti őket, majd frissíti a tools/_work/recordings.json listát.

Futtatás: python tools/render_kotta_melodies.py
"""
import hashlib
import json
import os
import re
import subprocess
import sys
from pathlib import Path

import imageio_ffmpeg

sys.stdout.reconfigure(encoding="utf-8")

ROOT = Path(__file__).resolve().parent.parent
MXML_DIR = ROOT / "tools" / "musicxml"
WORK = ROOT / "tools" / "_work"
WAV_DIR = WORK / "musescore_wav"
ASSET_AUDIO = ROOT / "app" / "src" / "main" / "assets" / "audio"
MUSESCORE = Path(r"C:\Program Files\MuseScore 4\bin\MuseScore4.exe")
FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()

TARGET_I = -12.0
TARGET_TP = -1.0
TARGET_LRA = 11.0
BITRATE = "24k"
FRAME_DURATION = "40"

# fájlnév (stem) -> pontos dalcím a catalog.json-ben
SONG_TITLES = {
    "bali_mulato": "Báli mulató",
    "banyasz_poharkoszonto": "Bányász pohárköszöntő",
    "gepesz_himnusz_dunaujvaros": "Gépész Himnusz (dunaújvárosi)",
    "rotschild_nota": "Rotschild nóta",
    "szep_a_banyaszelet": "Szép a bányászélet",
    "szep_varoska_sopron": "Szép városka Sopron",
    "szervezo_himnusz": "Szervező Himnusz",
    "udv_az_erdesznek": "Üdv az erdésznek",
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


def encode_wav_to_opus(wav_path: Path, ogg_path: Path):
    tmp = ogg_path.with_suffix(".tmp.ogg")
    stats = measure_loudness(wav_path)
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
        [FFMPEG, "-y", "-hide_banner", "-loglevel", "error", "-i", str(wav_path),
         "-vn", "-map_metadata", "-1", "-ar", "48000", "-ac", "1", "-af", af,
         "-c:a", "libopus", "-b:a", BITRATE, "-vbr", "on",
         "-compression_level", "10", "-frame_duration", FRAME_DURATION,
         "-application", "audio", str(tmp)],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    )
    if r.returncode != 0:
        raise RuntimeError(f"FFmpeg hiba ({wav_path.name}): {r.stderr[-300:]}")
    os.replace(tmp, ogg_path)


def main():
    if not MUSESCORE.exists():
        raise FileNotFoundError(f"Nem található a MuseScore Studio 4: {MUSESCORE}")

    WAV_DIR.mkdir(parents=True, exist_ok=True)
    ASSET_AUDIO.mkdir(parents=True, exist_ok=True)

    # 1. Batch WAV export MuseScore Studio 4-gyel (egy indítással az összes partitúra)
    jobs = []
    for stem in sorted(SONG_TITLES):
        src = MXML_DIR / f"{stem}.musicxml"
        if not src.exists():
            raise FileNotFoundError(f"Hiányzó MusicXML: {src}")
        jobs.append({"in": str(src), "out": str(WAV_DIR / f"{stem}.wav")})

    jobs_file = WAV_DIR / "jobs_wav.json"
    jobs_file.write_text(json.dumps(jobs, indent=2), encoding="utf-8")
    print(f"MuseScore Studio 4 WAV export indítása ({len(jobs)} kotta)…", flush=True)
    r = subprocess.run([str(MUSESCORE), "-j", str(jobs_file)], capture_output=True, text=True)
    if r.returncode != 0:
        raise RuntimeError(f"MuseScore 4 hiba (exit {r.returncode}): {r.stderr[-300:]}")

    # 2. 2-menetes EBU R128 normalizálás + 24k mono Opus tömörítés + recordings.json frissítése
    rec_path = WORK / "recordings.json"
    recs = json.loads(rec_path.read_text(encoding="utf-8"))
    # Korábbi MuseScore-generált bejegyzések cseréje
    recs = [x for x in recs if not str(x.get("origin", "")).startswith("musescore4/")]

    added = []
    for stem, title in sorted(SONG_TITLES.items()):
        wav = WAV_DIR / f"{stem}.wav"
        if not wav.exists() or wav.stat().st_size == 0:
            raise RuntimeError(f"Nem jött létre a WAV fájl: {wav}")
        origin = f"musescore4/{stem}.musicxml"
        rid = hashlib.sha1(origin.encode("utf-8")).hexdigest()[:12]
        ogg = ASSET_AUDIO / f"{rid}.ogg"
        encode_wav_to_opus(wav, ogg)
        dur = round(probe_duration(ogg), 1)
        entry = {
            "id": rid,
            "file": f"audio/{rid}.ogg",
            "title": title,
            "album": "Kottából generált dallam",
            "artist": "MuseScore 4 (kottából)",
            "duration": dur,
            "origin": origin,
            "srcSize": wav.stat().st_size,
        }
        recs.append(entry)
        added.append((title, ogg.name, dur, ogg.stat().st_size / 1024))
        print(f"  OK: {title:32s} -> {ogg.name} ({dur:4.1f}s, {ogg.stat().st_size/1024:5.1f} KB)", flush=True)

    rec_path.write_text(json.dumps(recs, ensure_ascii=False, indent=1), encoding="utf-8")
    tot_kb = sum(x[3] for x in added)
    print(f"Kész: {len(added)} kottából generált dallam hozzáadva ({tot_kb:.1f} KB összesen)")


if __name__ == "__main__":
    main()
