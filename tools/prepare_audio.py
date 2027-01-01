"""1. lépés: összegyűjti a forrásmappában található nóta-felvételeket, Opus (Ogg)
formátumba konvertálja őket az Android app assets mappájába, és egy
recordings.json listát készít róluk.

Futtatás:
  python tools/prepare_audio.py --sources <forrásmappa>
  (vagy a SELMEC_SOURCES_DIR környezeti változóval; újrafuttatható, a kész fájlokat kihagyja)
"""
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import imageio_ffmpeg

sys.stdout.reconfigure(encoding="utf-8")

ROOT = Path(__file__).resolve().parent.parent
WORK = ROOT / "tools" / "_work"
RAW = WORK / "raw"
ASSET_AUDIO = ROOT / "app" / "src" / "main" / "assets" / "audio"
FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()
BITRATE = "24k"
CHANNELS = "1"
FRAME_DURATION = "40"
# EBU R128 célhangerő: -12 LUFS (telefon hangszórón is hangos, tiszta, 0 clipping -1.0 dBTP limittel)
TARGET_I = -12.0
TARGET_TP = -1.0
TARGET_LRA = 11.0
AUDIO_EXT = {".mp3", ".wma", ".m4a", ".ogg", ".wav", ".flac", ".aac", ".opus"}

# zip fájl -> (album megjelenített neve, előadó)
ZIP_ALBUMS = {
    "BACSÓ ADRIÁN - Diákdalok.zip": ("Diákdalok", "Bacsó Adrián"),
    "Bányász-Kohász Dalkör Salgótarján.zip": ("Bányász-Kohász Dalkör", "Salgótarjáni Bányász-Kohász Dalkör"),
    "Geo (30 éves jubileumi - vágott).zip": ("30 éves jubileumi", "GEO Székesfehérvár"),
    "GEO - 2003 (Csak csengj kupa).zip": ("Csak csengj kupa (2003)", "GEO Székesfehérvár"),
    "Selmeci dalok.zip": ("Selmeci dalok", "Bursch"),
    "Soproni.zip": ("Soproni nóták", "Sopron"),
    "Szakestély tartatik.zip": ("Szakestély tartatik", "Szakestély tartatik"),
    "Tatabányai Bányász Hagyományt Őrzők Férfikara - A mi dalaink.zip": (
        "A mi dalaink", "Tatabányai Bányász Hagyományt Őrzők Férfikara"),
}


def fix_zip_name(info: zipfile.ZipInfo) -> str:
    name = info.filename
    if not info.flag_bits & 0x800:
        try:
            name = name.encode("cp437").decode("cp852")
        except UnicodeError:
            pass
    return name


def clean_title(stem: str) -> str:
    t = stem
    t = re.sub(r"\(mp3cut\.net\)", "", t)
    t = re.sub(r"^(GEO|Sopron|Bursch)\s*-\s*", "", t)
    t = re.sub(r"^\d{1,2}\s*[-.]\s*", "", t)
    t = re.sub(r"^\d{1,2}\.\s*", "", t)
    t = t.replace("SzQke", "Szőke").replace("Gaudamus", "Gaudeamus")
    t = re.sub(r"\.{2,}$", "…", t.strip())
    t = re.sub(r"\.$", "", t)
    return t.strip(" -")


def collect(sources_dir: Path):
    """Visszaadja a (forrás_fájl, album, előadó, cím, azonosító_kulcs) listát."""
    items = []
    RAW.mkdir(parents=True, exist_ok=True)
    for zname, (album, artist) in ZIP_ALBUMS.items():
        zpath = sources_dir / zname
        if not zpath.exists():
            print("HIÁNYZIK:", zname)
            continue
        with zipfile.ZipFile(zpath) as zf:
            for info in zf.infolist():
                if info.is_dir():
                    continue
                name = fix_zip_name(info)
                p = Path(name)
                if p.suffix.lower() not in AUDIO_EXT:
                    continue
                stem = p.stem
                if re.search(r"(^|- )szöveg$", stem, re.I):
                    continue  # prózai közjátékok, nem nóták
                sub_album = album
                sub_artist = artist
                if zname == "Selmeci dalok.zip":
                    if stem.startswith("Bursch"):
                        sub_album = "Bursch nóták"
                    else:
                        sub_artist = "Selmeci dalok"
                        if "Himnuszok" in p.parts:
                            sub_album = "Selmeci dalok – Himnuszok"
                dest = RAW / zpath.stem / p.name
                if not dest.exists():
                    dest.parent.mkdir(parents=True, exist_ok=True)
                    with zf.open(info) as src, open(dest, "wb") as out:
                        out.write(src.read())
                items.append((dest, sub_album, sub_artist, clean_title(stem), f"{zname}/{name}"))

    dudujka_wma = sources_dir / "notázás" / "Dudujka_volgyi_Rokak_notak" / "wma"
    if dudujka_wma.exists():
        for f in sorted(dudujka_wma.glob("*.wma")):
            rel = f.relative_to(sources_dir).as_posix()
            items.append((f, "Nóták", "Dudujka-völgyi Rókák", clean_title(f.stem), rel))
    notazas_root = sources_dir / "notázás"
    dudujka_dir = notazas_root / "Dudujka_volgyi_Rokak_notak"
    if notazas_root.exists():
        for f in sorted(notazas_root.rglob("*")):
            if not f.is_file() or f.suffix.lower() not in AUDIO_EXT:
                continue
            if dudujka_dir in f.parents:
                continue
            title, sep, artist = f.stem.partition(" -")
            cleaned = clean_title(title)
            cleaned = {
                "T": "Tíz kicsi erdőmester",
                "Tiz kicsi erdőmester": "Tíz kicsi erdőmester",
                "Vivat": "Vivat Bacchus!",
            }.get(cleaned, cleaned)
            has_artist = bool(sep and artist.strip())
            artist_name = artist.strip() if has_artist else "Közösségi gyűjtemény"
            album_name = "Egyéni felvétel" if has_artist else "Selmeci diáknóták"
            rel = f.relative_to(sources_dir).as_posix()
            items.append((f, album_name, artist_name, cleaned, rel))
    notak_dir = sources_dir / "Nóták"
    if notak_dir.exists():
        for f in sorted(notak_dir.glob("*")):
            if f.is_file() and f.suffix.lower() in AUDIO_EXT:
                rel = f.relative_to(sources_dir).as_posix()
                items.append((f, "Selmeci diáknóták", "Közösségi gyűjtemény", clean_title(f.stem), rel))
    return items


def probe_duration(path: Path) -> float:
    r = subprocess.run([FFMPEG, "-hide_banner", "-i", str(path)], capture_output=True, text=True,
                       encoding="utf-8", errors="replace")
    m = re.search(r"Duration: (\d+):(\d+):(\d+\.\d+)", r.stderr)
    if not m:
        return 0.0
    h, mi, s = m.groups()
    return int(h) * 3600 + int(mi) * 60 + float(s)


def measure_loudness(src: Path):
    """1. menet: megméri a forrásfájl EBU R128 hangerejét a lineáris 2-menetes normalizáláshoz."""
    af = f"loudnorm=I={TARGET_I}:TP={TARGET_TP}:LRA={TARGET_LRA}:print_format=json"
    r = subprocess.run(
        [FFMPEG, "-hide_banner", "-i", str(src), "-vn", "-ac", CHANNELS, "-af", af, "-f", "null", "-"],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    )
    m = re.search(r"\{[^{}]+\}", r.stderr, re.S)
    if not m:
        return None
    try:
        data = json.loads(m.group(0))
        # -inf esetén (teljesen néma fájl) ne alkalmazzunk 2-menetest
        if any(str(data.get(k, "")).lower() in ("-inf", "inf", "nan", "")
               for k in ("input_i", "input_tp", "input_lra", "input_thresh", "target_offset")):
            return None
        return data
    except Exception:
        return None


def convert(item, force=False):
    src, album, artist, title, origin = item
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
        r = subprocess.run([FFMPEG, "-y", "-hide_banner", "-loglevel", "error", "-i", str(src),
                            "-vn", "-map_metadata", "-1", "-af", af, "-ar", "48000", "-ac", CHANNELS,
                            "-c:a", "libopus", "-b:a", BITRATE, "-vbr", "on", "-compression_level", "10",
                            "-frame_duration", FRAME_DURATION, "-application", "audio", str(tmp)],
                           capture_output=True, text=True, encoding="utf-8", errors="replace")
        if r.returncode != 0:
            print("HIBA:", src, r.stderr[-300:])
            if tmp.exists():
                tmp.unlink()
            return None
        os.replace(tmp, out)
    dur = probe_duration(out)
    return {"id": rid, "file": f"audio/{rid}.ogg", "title": title, "album": album,
            "artist": artist, "duration": round(dur, 1), "origin": origin,
            "srcSize": src.stat().st_size}


def recompress_existing():
    """A meglévő, már -12 LUFS-ra normalizált assets/audio/*.ogg fájlokat újrakódolja mono 24k Opus-ra."""
    files = sorted(ASSET_AUDIO.glob("*.ogg"))
    before = sum(f.stat().st_size for f in files)
    print(f"{len(files)} meglévő felvétel újratömörítése mono {BITRATE} Opus-ra (frame {FRAME_DURATION} ms)…")

    def work(path: Path):
        tmp = path.with_suffix(".tmp.ogg")
        r = subprocess.run(
            [FFMPEG, "-y", "-hide_banner", "-loglevel", "error", "-i", str(path),
             "-vn", "-map_metadata", "-1", "-ar", "48000", "-ac", CHANNELS,
             "-af", "alimiter=limit=0.89:level=false",
             "-c:a", "libopus", "-b:a", BITRATE, "-vbr", "on",
             "-compression_level", "10", "-frame_duration", FRAME_DURATION,
             "-application", "audio", str(tmp)],
            capture_output=True, text=True, encoding="utf-8", errors="replace",
        )
        if r.returncode != 0:
            print("HIBA:", path.name, r.stderr[-200:])
            if tmp.exists():
                tmp.unlink()
            return False
        os.replace(tmp, path)
        return True

    with ThreadPoolExecutor(max_workers=max(2, (os.cpu_count() or 4) - 1)) as ex:
        ok = sum(1 for x in ex.map(work, files) if x)
    after = sum(f.stat().st_size for f in ASSET_AUDIO.glob("*.ogg"))
    print(f"Kész: {ok}/{len(files)} fájl | {before/1024/1024:.2f} MB -> {after/1024/1024:.2f} MB ({after/before*100:.1f}%)")


def main():
    parser = argparse.ArgumentParser(description="Nóta-felvételek Opus konverziója és normalizálása")
    parser.add_argument("--sources", default=os.environ.get("SELMEC_SOURCES_DIR", ""),
                        help="Forrásmappa elérési útja (vagy SELMEC_SOURCES_DIR környezeti változó)")
    parser.add_argument("--force", action="store_true", help="Minden fájl újrakonvertálása")
    parser.add_argument("--recompress-existing", action="store_true",
                        help="Meglévő assets/audio/*.ogg fájlok újratömörítése")
    args = parser.parse_args()

    if args.recompress_existing:
        recompress_existing()
        return
    if not args.sources:
        parser.error("Add meg a forrásmappát (--sources <mappa> vagy SELMEC_SOURCES_DIR)!")
    sources_dir = Path(args.sources)
    ASSET_AUDIO.mkdir(parents=True, exist_ok=True)
    items = collect(sources_dir)
    mode = "újrakonvertálás 2-menetes loudnorm-mal" if args.force else "konvertálás"
    print(f"{len(items)} felvétel, {mode} mono {BITRATE} Opus-ra ({TARGET_I} LUFS)…")
    with ThreadPoolExecutor(max_workers=max(2, (os.cpu_count() or 4) - 1)) as ex:
        results = [r for r in ex.map(lambda it: convert(it, force=args.force), items) if r]
    # A MuseScore-ral generált kottadallamok, a dunaújvárosi és az online importok megtartása
    rec_path = WORK / "recordings.json"
    if rec_path.exists():
        prev = json.loads(rec_path.read_text(encoding="utf-8"))
        preserved = [x for x in prev if str(x.get("origin", "")).startswith(("musescore4/", "yt_dunaujvaros/", "online/"))]
        results.extend(preserved)
    keep = {r["file"].split("/")[1] for r in results}
    for f in ASSET_AUDIO.glob("*.ogg"):
        if f.name not in keep:
            f.unlink()
    rec_path.write_text(json.dumps(results, ensure_ascii=False, indent=1), encoding="utf-8")
    total = sum(r["duration"] for r in results)
    size = sum((ASSET_AUDIO / r["file"].split("/")[1]).stat().st_size for r in results)
    print(f"Kész: {len(results)} felvétel, {total/3600:.1f} óra, {size/1e6:.0f} MB")


if __name__ == "__main__":
    main()
