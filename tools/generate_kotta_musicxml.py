"""Létrehozza a 8 kottás, de hangfájl nélküli selmeci nóta MusicXML partitúráját
a bescannelt kották alapján, MuseScore Studio 4-es dallamgeneráláshoz.

Futtatás: python tools/generate_kotta_musicxml.py
Kimenet:  tools/musicxml/*.musicxml
"""
import argparse
import os
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")

ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "tools" / "musicxml"

DIV = 24  # 1 negyed = 24 -> nyolcad=12, tizenhatod=6, triola nyolcad=8

DUR_MAP = {
    "1":  (96, "whole", False, False),
    "2.": (72, "half", True, False),
    "2":  (48, "half", False, False),
    "4.": (36, "quarter", True, False),
    "4":  (24, "quarter", False, False),
    "8.": (18, "eighth", True, False),
    "8":  (12, "eighth", False, False),
    "16": (6,  "16th", False, False),
    "8t": (8,  "eighth", False, True),  # 3:2 triola nyolcad
}

KEY_ALTERS = {
    -2: {"B": -1, "E": -1},
    -1: {"B": -1},
    0:  {},
    1:  {"F": 1},
    2:  {"F": 1, "C": 1},
}


def parse_token(tok: str):
    """Formátum: 'Bb4:8.' vagy 'R:4' vagy 'G#4:8[slur_start,tie_start]'."""
    flags = set()
    m = re.match(r"^([^:\[]+):([^\[]+)(?:\[([^\]]+)\])?$", tok.strip())
    if not m:
        raise ValueError(f"Hibás hang token: {tok!r}")
    pitch_s, dur_s, fl_s = m.groups()
    if fl_s:
        flags = {x.strip() for x in fl_s.split(",") if x.strip()}
    if dur_s not in DUR_MAP:
        raise ValueError(f"Ismeretlen ritmusérték: {dur_s!r} ({tok!r})")
    dur, ntype, dot, triplet = DUR_MAP[dur_s]
    if pitch_s == "R":
        return {"rest": True, "dur": dur, "type": ntype, "dot": dot, "triplet": triplet, "flags": flags}
    pm = re.match(r"^([A-G])([#b]?)(-?\d)$", pitch_s)
    if not pm:
        raise ValueError(f"Hibás hangmagasság: {pitch_s!r}")
    step, acc, octv = pm.groups()
    alter = 1 if acc == "#" else (-1 if acc == "b" else 0)
    return {
        "rest": False, "step": step, "alter": alter, "octave": int(octv),
        "dur": dur, "type": ntype, "dot": dot, "triplet": triplet, "flags": flags,
    }


def build_musicxml(title: str, fifths: int, beats: int, beat_type: int, tempo: int,
                   measures: list, common_time: bool = False) -> str:
    """Felépíti a teljes MusicXML 4.0 dokumentumot, ütemenkénti ütemmutató-ellenőrzéssel."""
    expected_bar_dur = beats * (DIV * 4 // beat_type)
    base_key = KEY_ALTERS[fifths]

    lines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        '<score-partwise version="4.0">',
        f'  <work><work-title>{title}</work-title></work>',
        '  <part-list>',
        '    <score-part id="P1">',
        '      <part-name>Zongora</part-name>',
        '      <score-instrument id="P1-I1"><instrument-name>Piano</instrument-name></score-instrument>',
        '      <midi-instrument id="P1-I1"><midi-channel>1</midi-channel><midi-program>1</midi-program><volume>85</volume></midi-instrument>',
        '    </score-part>',
        '  </part-list>',
        '  <part id="P1">',
    ]

    for idx, mdef in enumerate(measures):
        if isinstance(mdef, str):
            mdef = {"notes": mdef}
        tokens = [parse_token(t) for t in mdef["notes"].split() if t.strip()]
        bar_dur = sum(t["dur"] for t in tokens)
        is_pickup = mdef.get("pickup", False)
        allow_short = mdef.get("allow_short", False)
        if not is_pickup and not allow_short and bar_dur != expected_bar_dur:
            raise ValueError(
                f"[{title}] {idx + 1}. ütem hibás összhossz: {bar_dur} != {expected_bar_dur} ({mdef['notes']})"
            )

        mnum = 0 if is_pickup else (idx if measures[0] and isinstance(measures[0], dict) and measures[0].get("pickup") else idx + 1)
        impl = ' implicit="yes"' if is_pickup else ""
        lines.append(f'    <measure number="{mnum}"{impl}>')

        # Bal oldali ütemvonal / ismétlés / ház
        left_repeat = mdef.get("repeat_start", False)
        ending_start = mdef.get("ending_start")
        if left_repeat or ending_start:
            lines.append('      <barline location="left">')
            if left_repeat:
                lines.append('        <bar-style>heavy-light</bar-style>')
                lines.append('        <repeat direction="forward"/>')
            if ending_start:
                lines.append(f'        <ending number="{ending_start}" type="start"/>')
            lines.append('      </barline>')

        if idx == 0:
            sym = ' symbol="common"' if common_time else ""
            lines += [
                '      <attributes>',
                f'        <divisions>{DIV}</divisions>',
                f'        <key><fifths>{fifths}</fifths><mode>major</mode></key>',
                f'        <time{sym}><beats>{beats}</beats><beat-type>{beat_type}</beat-type></time>',
                '        <clef><sign>G</sign><line>2</line></clef>',
                '      </attributes>',
                '      <direction placement="above">',
                '        <direction-type>',
                f'          <metronome><beat-unit>quarter</beat-unit><per-minute>{tempo}</per-minute></metronome>',
                '        </direction-type>',
                f'        <sound tempo="{tempo}"/>',
                '      </direction>',
            ]

        bar_alters = dict(base_key)
        triplet_pos = 0
        for n in tokens:
            lines.append('      <note>')
            if n["rest"]:
                lines.append('        <rest/>')
            else:
                lines.append('        <pitch>')
                lines.append(f'          <step>{n["step"]}</step>')
                if n["alter"] != 0:
                    lines.append(f'          <alter>{n["alter"]}</alter>')
                lines.append(f'          <octave>{n["octave"]}</octave>')
                lines.append('        </pitch>')
            lines.append(f'        <duration>{n["dur"]}</duration>')
            if "tie_stop" in n["flags"]:
                lines.append('        <tie type="stop"/>')
            if "tie_start" in n["flags"]:
                lines.append('        <tie type="start"/>')
            lines.append(f'        <type>{n["type"]}</type>')
            if n["dot"]:
                lines.append('        <dot/>')
            if not n["rest"]:
                cur = bar_alters.get(n["step"], 0)
                if n["alter"] != cur:
                    acc_name = {1: "sharp", -1: "flat", 0: "natural"}[n["alter"]]
                    lines.append(f'        <accidental>{acc_name}</accidental>')
                    bar_alters[n["step"]] = n["alter"]
            if n["triplet"]:
                lines.append('        <time-modification><actual-notes>3</actual-notes><normal-notes>2</normal-notes></time-modification>')
            notations = []
            if "tie_stop" in n["flags"]:
                notations.append('<tied type="stop"/>')
            if "tie_start" in n["flags"]:
                notations.append('<tied type="start"/>')
            if "slur_start" in n["flags"]:
                notations.append('<slur type="start" number="1"/>')
            if "slur_stop" in n["flags"]:
                notations.append('<slur type="stop" number="1"/>')
            if n["triplet"]:
                if triplet_pos == 0:
                    notations.append('<tuplet type="start" bracket="no"/>')
                elif triplet_pos == 2:
                    notations.append('<tuplet type="stop"/>')
                triplet_pos = (triplet_pos + 1) % 3
            else:
                triplet_pos = 0
            if notations:
                lines.append('        <notations>' + "".join(notations) + '</notations>')
            lines.append('      </note>')

        # Jobb oldali ütemvonal / ismétlés / ház / záróvonal
        right_repeat = mdef.get("repeat_end", False)
        ending_stop = mdef.get("ending_stop")
        ending_disc = mdef.get("ending_disc")
        double_bar = mdef.get("double_bar", False)
        is_last = idx == len(measures) - 1
        if right_repeat or ending_stop or ending_disc or double_bar or is_last:
            lines.append('      <barline location="right">')
            if right_repeat or is_last:
                lines.append('        <bar-style>light-heavy</bar-style>')
            elif double_bar:
                lines.append('        <bar-style>light-light</bar-style>')
            if ending_stop:
                lines.append(f'        <ending number="{ending_stop}" type="stop"/>')
            if ending_disc:
                lines.append(f'        <ending number="{ending_disc}" type="discontinue"/>')
            if right_repeat:
                lines.append('        <repeat direction="backward"/>')
            lines.append('      </barline>')

        lines.append('    </measure>')

    lines += ['  </part>', '</score-partwise>']
    return "\n".join(lines) + "\n"


def get_songs():
    songs = {}

    # 1. Báli mulató (koll_bali_mulato.webp) — F-dúr, 2/4, triolás induló
    songs["bali_mulato"] = build_musicxml(
        title="Báli mulató", fifths=-1, beats=2, beat_type=4, tempo=92,
        measures=[
            "F4:8t F4:8t F4:8t F4:8t F4:8t F4:8t",
            "F4:8t F4:8t F4:8t G4:8t G4:8t G4:8t",
            "A4:8t A4:8t A4:8t A4:8t A4:8t A4:8t",
            "C4:4 Bb4:8. A4:16",
            "G4:4 R:4",
            "G4:8t F4:8t G4:8t A4:8t Bb4:8t A4:8t",
            "G4:8t F4:8t E4:8t E4:8. D4:16",
            "C4:8 R:8 G4:8t F4:8t G4:8t",
            "G4:8t A4:8t G4:8t F4:8t E4:8t D4:8t",
            "E4:8. D4:16 C4:8 C4:8",
            "A4:8t A4:8t A4:8t G4:8. Bb4:16",
            "C5:8t C5:8t C5:8t A4:8 R:8",
            "A4:8t D5:8t D5:8t D5:8t C5:8t C5:8t",
            "C5:8t Bb4:8t Bb4:8t Bb4:8t A4:8t A4:8t",
            "G4:8t D5:8t D5:8t C5:8. E5:16",
            "E5:8t D5:8t E5:8t F5:4",
        ],
    )

    # 3. Gépész Himnusz (dunaújvárosi) (koll_gepesz_himnusz_dunaujvaros.webp) — F-dúr, 4/4
    songs["gepesz_himnusz_dunaujvaros"] = build_musicxml(
        title="Gépész himnusz (dunaújvárosi)", fifths=-1, beats=4, beat_type=4, tempo=96, common_time=True,
        measures=[
            # 1-4
            "A4:4 A4:8. A4:16 A4:4. A4:8",
            "G4:8. A4:16 Bb4:8. G4:16 A4:2",
            "A4:8. A4:16 A4:8 G4:8 F4:4 A4:4",
            "G4:8 F4:8 E4:8 D4:8 C4:2",
            # 5-8
            "A4:4 A4:8 A4:8 A4:8 A4:8 A4:8 A4:8",
            "G4:8. A4:16 Bb4:8. G4:16 A4:2",
            "C5:8 C5:8 C5:8 D5:8 C5:8 Bb4:8 A4:8 G4:8",
            "F4:8 F4:8 G4:8 G4:8 A4:2",
            # 9-11
            "Bb4:8 Bb4:4 Bb4:8 A4:4. A4:16 A4:16",
            "G4:8 A4:8 Bb4:8 G4:8 A4:2",
            "D5:4 A4:4 D5:4 A4:4",
            # 12-15
            "C5:8 Bb4:8 A4:8 G4:8 F4:2",
            "Bb4:8 Bb4:8 F4:8 Bb4:8 A4:8 G4:8 F4:4",
            "A4:8 G4:8 F4:8 E4:8 D4:2",
            "Bb4:8 Bb4:8 F4:8 Bb4:8 A4:8 G4:8 F4:4",
            # 16-19
            "A4:8 G4:8 F4:8 E4:8 D4:2",
            "A4:8 G#4:8 A4:8 B4:8 C5:8 B4:8 A4:4",
            "G4:8 F4:8 E4:8 F4:8 G4:4 A4:4",
            "A4:4 G#4:8 A4:8 B4:8 C5:8 B4:8 A4:8",
            # 20-21
            "D5:4 D5:4 C5:4 B4:4",
            "C5:2 C5:4 R:4",
        ],
    )

    # 4. Rotschild nóta (koll_rotschild_nota.webp) — F-dúr, 2/4
    songs["rotschild_nota"] = build_musicxml(
        title="Rotschild nóta", fifths=-1, beats=2, beat_type=4, tempo=104,
        measures=[
            {"notes": "R:8 C4:8", "pickup": True},
            "F4:8 F4:8 F4:8 F4:8",
            "F4:4 R:8 G4:8",
            "A4:8 A4:8 G4:8 A4:8",
            "D5:4 C5:4",
            "R:8 A4:8 C5:8 Bb4:8",
            "G4:4[tie_start] G4:8[tie_stop] Bb4:8",
            "A4:8 G4:8 F4:4",
            "R:4 R:8 C4:8",
            "F4:8 A4:8 C5:4",
            "C5:8 C5:8 B4:8 C5:8",
            "D5:4 C5:4",
            "C5:8 A4:8 C5:8 Bb4:8",
            "G4:4[tie_start] G4:8[tie_stop] Bb4:8",
            "A4:8 G4:8 F4:4",
            "R:4 R:8 C4:8",
            {"notes": "C5:8t[slur_start] C5:8t C5:8t[slur_stop] C5:8t[slur_start] C5:8t C5:8t[slur_stop]", "repeat_start": True},
            "C5:8t[slur_start] C5:8t C5:8t[slur_stop] C5:4",
            "A4:8t[slur_start] G4:8t A4:8t[slur_stop] A4:8t[slur_start] A4:8t C5:8t[slur_stop]",
            "C5:8t[slur_start] C5:8t C5:8t[slur_stop] C5:4",
            "C5:4. F5:8",
            "E5:4. D5:8",
            "D5:4. C5:8",
            "C5:4. A4:8",
            "D5:8 D5:8 C5:4",
            "Bb4:8 G4:8 C5:4",
            "Bb4:8 G4:8 F4:4",
            {"notes": "R:4 R:8 A4:8", "ending_start": 1, "ending_stop": 1, "repeat_end": True},
            {"notes": "R:4", "ending_start": 2, "ending_disc": 2, "allow_short": True},
        ],
    )

    # 5. Szép a bányászélet (koll_szep_a_banyaszelet.webp) — C-dúr, 3/4
    songs["szep_a_banyaszelet"] = build_musicxml(
        title="Szép a bányászélet", fifths=0, beats=3, beat_type=4, tempo=104,
        measures=[
            # 1-4
            "G4:4. F4:8 E4:8 G4:8",
            "G4:8[slur_start] G3:8[slur_stop] C4:4 R:4",
            "E4:8[slur_start] F4:8[slur_stop] G4:8 A4:8 G4:8[slur_start] F4:8[slur_stop]",
            "F4:4[slur_start] E4:4[slur_stop] R:4",
            # 5-8
            "G4:4. F4:8 E4:8 G4:8",
            "G4:8[slur_start] G3:8[slur_stop] C4:4 R:4",
            "E4:8[slur_start] F4:8[slur_stop] G4:8 A4:8 G4:8[slur_start] F4:8[slur_stop]",
            "F4:4[slur_start] E4:4[slur_stop] R:4",
            # 9-12
            "Bb4:8 G4:8 C4:4. Bb4:8",
            "A4:8[slur_start] C4:8[slur_stop] F4:2",
            "Bb4:8 G4:8 C4:4. Bb4:8",
            "A4:8[slur_start] C4:8[slur_stop] F4:2",
            # 13-16
            "F4:8. F4:16 F4:8 F4:8 F4:8 F4:8",
            "D4:4 G4:2",
            "G4:8. A4:16 G4:8 F4:8 E4:8 D4:8",
            "E4:8[slur_start] D4:8[slur_stop] C4:4 C4:8 E4:8",
            # 17-22 (ismétlés + 1./2. ház)
            {"notes": "E4:16 G3:8. E4:4 E4:8 F4:8", "repeat_start": True},
            "G4:8. E4:16 G4:4 G4:8 C5:8",
            {"notes": "B4:4. A4:8 G4:8 F4:8", "ending_start": 1},
            {"notes": "E4:16 A4:8. G4:4 C4:8 E4:8", "ending_stop": 1, "repeat_end": True},
            {"notes": "C5:8. B4:16 B4:8 A4:8 G4:8 B4:8", "ending_start": 2},
            {"notes": "C5:2", "ending_disc": 2, "allow_short": True},
        ],
    )

    # 6. Szép városka Sopron (koll_szep_varoska_sopron.webp) — F-dúr, 2/4
    songs["szep_varoska_sopron"] = build_musicxml(
        title="Szép városka Sopron", fifths=-1, beats=2, beat_type=4, tempo=108,
        measures=[
            {"notes": "C5:8", "pickup": True},
            "A4:8 F4:8 G4:8 C4:8",
            "F4:8 R:8 F4:8 R:8",
            "F4:8 R:8 F4:8 R:8",
            "F4:8 C5:8 A4:8 F4:8",
            "G4:8 C4:8 F4:4",
            {"notes": "R:4 R:8 C5:8", "repeat_start": True},
            "C5:8. C5:16 C5:8 F5:8",
            "D5:4 C5:8 R:8",
            "Bb4:8 Bb4:16 Bb4:16 Bb4:8 Bb4:16 D5:16",
            "C5:8 C5:8 C5:8 C5:8",
            "A4:8 F4:8 G4:8 C4:8",
            "F4:8 R:8 F4:8 R:8",
            "F4:8 R:8 F4:8 R:8",
            "F4:8 C5:8 A4:8 F4:8",
            {"notes": "G4:8 C4:8 F4:4", "repeat_end": True},
        ],
    )

    # 7. Szervező Himnusz (koll_szervezo_himnusz.webp) — C-dúr, 4/4
    songs["szervezo_himnusz"] = build_musicxml(
        title="Szervező Himnusz", fifths=0, beats=4, beat_type=4, tempo=96, common_time=True,
        measures=[
            {"notes": "E4:4", "pickup": True},
            "D4:2 E4:4 C5:4",
            "G4:4. G4:8 F4:4. G4:8",
            "F4:2 R:2",
            "E4:8 E4:4 F4:8 F4:4 G4:8 F4:8",
            "D4:4 E4:4 E4:2",
            "G4:8 G4:4 A4:8 B4:8 A4:8 B4:8 C5:8",
            "D5:4[slur_start] C5:4[slur_stop] B4:4 R:4",
            "B4:4 G4:4 E5:4 D5:4",
            "C5:4 C5:4 C5:8 B4:8 C5:4",
            "G4:4. C5:8 C5:4 D5:4",
            "E5:4 D5:4 C5:2",
            "E5:4. D5:8 C5:4 A4:4",
            "F4:4 A4:4 G4:4. R:8",
            "G4:8 G4:4 A4:8 B4:8 A4:8 B4:8 C5:8",
            "D5:4 C5:4 B4:4 R:8 C5:8",
            "E5:4 D5:8 C5:8 A4:8 B4:8 C5:4",
            "C5:4 C5:4. R:8 R:4",
        ],
    )

    # 8. Üdv az erdésznek (koll_udv_az_erdesznek.webp) — C-dúr, 3/4
    songs["udv_az_erdesznek"] = build_musicxml(
        title="Üdv az erdésznek", fifths=0, beats=3, beat_type=4, tempo=104,
        measures=[
            {"notes": "G4:4", "pickup": True},
            "G4:8. F4:16 E4:8 G4:8 C5:8 E4:8",
            "G4:8. A4:16 G4:4 G4:4",
            "F4:8. E4:16 D4:8 A4:8 G4:8 F4:8",
            "E4:8 D4:8 E4:8 F4:8 G4:4",
            "E4:4 G4:8. F4:16 E4:8 F4:8",
            "E5:4 D5:4 B4:8 A4:8",
            "A4:4 R:4 R:8 A4:8",
            "G4:8. A4:16 G4:8 A4:8 B4:8 C5:8",
            {"notes": "D5:8 B4:8 D5:4 C5:4", "double_bar": True},
            "G4:8 F4:8 E4:8 G4:8 C5:8 E4:8",
            "G4:8. A4:16 G4:4 R:4",
            "F4:8 E4:8 D4:8 A4:8 G4:8 F4:8",
            "E4:8 D4:8 E4:8 F4:8 G4:4",
            "E4:4 G4:8. F4:16 E4:8 G4:8",
            "C5:8 B4:8 B4:8. A4:16 A4:4",
            "R:4 G4:8. A4:16 G4:8 A4:8",
            "B4:8 C5:8 D5:8 B4:8 D5:4",
            "C5:4 E5:8. E5:16 E5:4",
            "D5:8 C5:8 A4:4 D5:8. D5:16",
            "D5:4 C5:8 B4:8 G4:4",
            "G4:8 A4:8 B4:8 C5:8 D5:4",
            "B4:4 E5:8 D5:8 C5:8 B4:8",
            {"notes": "A4:4 G4:4", "allow_short": True},
        ],
    )

    return songs


def main():
    parser = argparse.ArgumentParser(description="MusicXML partitúrák létrehozása a kottás nótákhoz")
    parser.add_argument("--sources", default=os.environ.get("SELMEC_SOURCES_DIR", ""),
                        help="Opcionális forrásmappa (ha külső MusicXML átvétele szükséges)")
    args = parser.parse_args()

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    # 2. Bányász pohárköszöntő: a meglévő MusicXML átvétele tiszta zongora hangszereléssel
    if args.sources:
        src_banyasz = Path(args.sources) / "Nóták" / "Musicxml" / "Banyasz_poharkoszonto.musicxml"
        if src_banyasz.exists():
            xml = src_banyasz.read_text(encoding="utf-8")
            xml = xml.replace("<part-name>Ének</part-name>", "<part-name>Zongora</part-name>")
            xml = xml.replace("<instrument-name>Voice</instrument-name>", "<instrument-name>Piano</instrument-name>")
            xml = xml.replace("<midi-program>53</midi-program>", "<midi-program>1</midi-program>")
            (OUT_DIR / "banyasz_poharkoszonto.musicxml").write_text(xml, encoding="utf-8")
            print("OK: banyasz_poharkoszonto.musicxml (MusicXML -> Piano)")

    for key, xml in get_songs().items():
        # XML szintaxis ellenőrzése
        ET.fromstring(xml)
        out = OUT_DIR / f"{key}.musicxml"
        out.write_text(xml, encoding="utf-8")
        print(f"OK: {out.name}")


if __name__ == "__main__":
    main()
