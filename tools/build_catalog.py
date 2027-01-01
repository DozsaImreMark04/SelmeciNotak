"""2. lépés: felépíti az app katalógusát (assets/catalog.json + assets/kotta/*).

Források (a --sources mappából vagy a SELMEC_SOURCES_DIR környezeti változóból):
  * Nóták 2023.pdf                             -> szöveg, megjegyzés, kategória
  * Kollegalitás (Dunaújváros) kottás daljegyzet -> kotta + szöveg
  * Kottagyűjtemény (*.jpg) és MusicXML        -> kotta + szöveg
  * tools/_work/recordings.json                -> felvételek

Futtatás:
  python tools/build_catalog.py --sources <forrásmappa>
"""
import argparse
import difflib
import hashlib
import html
import json
import os
import re
import shutil
import sys
import unicodedata
import xml.etree.ElementTree as ET
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import pymupdf
from PIL import Image

sys.stdout.reconfigure(encoding="utf-8")

ROOT = Path(__file__).resolve().parent.parent
WORK = ROOT / "tools" / "_work"
ASSETS = ROOT / "app" / "src" / "main" / "assets"
KOTTA_OUT = ASSETS / "kotta"
MXML_DIR = ROOT / "tools" / "musicxml"
EXTRA_SONGS_FILE = ROOT / "tools" / "extra_songs.json"
AUDIO_LYRICS_FILE = ROOT / "tools" / "audio_lyrics.json"
EXTRA_LYRICS_FILE = ROOT / "tools" / "extra_lyrics.json"

SRC_PDF = "Nóták 2023 daloskönyv"
SRC_KOLL = "Kollegalitás Asztaltársaság (Dunaújváros) daljegyzet"
SRC_SHEET_COLLECTION = "Kottagyűjtemény"

# Kézi összerendelések: (normalizált) felvétel/forrás cím -> dal címe
ALIASES = {
    "gaudeamus igitur": "Gaudeamus",
    "gaudamus": "Gaudeamus",
    "a pincemelyen": "A pince mélyén",
    "pince melyen": "A pince mélyén",
    "preases dala": "Praeses dala",
    "a preases dala": "Praeses dala",
    "a praeses dala": "Praeses dala",
    "fiuk ha majd remeg kezemben": "Praeses dala",
    "elnokvalasztasra": "Elnökválasztó",
    "elnokvalaszto dal": "Elnökválasztó",
    "elnokkoszonto": "Dal az Elnökhöz",
    "vendeg koszonto": "Vendégköszöntő",
    "banyaszhimnusz": "Bányász Himnusz",
    "erdeszhimnusz": "Erdész Himnusz",
    "kohaszhimnusz": "Kohász Himnusz",
    "krampampuli dal": "Krampampuli",
    "utjan a vilagnak": "Útján e világnak",
    "mindnyajan jartunk egyszer": "Az öreg diák dala",
    "mindnyajan jartunk": "Az öreg diák dala",
    "mindnyajan voltunk egyszer": "Az öreg diák dala",
    "brennberg banyan tuz van kiutve": "Brennbergi nóta",
    "lakom az flandorfer utca 20": "Flandorffer utca",
    "bummfalva": "Bumfalva",
    "ha steingrubeban": "Steingrubeni induló",
    "ha steingrubeban ora volna": "Steingrubeni induló",
    "koccints selmecunk eljen": "Koccints! Selmecünk…",
    "koccints selmecunk": "Koccints! Selmecünk…",
    "mi lenne hogyha egyutt innank": "General Poppenheimer",
    "mi lenne hogy ha egyutt": "General Poppenheimer",
    "mi lenne hogyha": "General Poppenheimer",
    "meg azt mondjak nem merek": "Azt mondják, hogy nem merek",
    "azt mondjak hogy nem merek": "Azt mondják, hogy nem merek",
    "ontesz nota": "Öntésznóta",
    "mikor az ontesz megszuletett": "Öntésznóta",
    "lehulott a": "Lehullott a bükkfa erdő…",
    "majd ha a foldi muszak": "Ha majd a földi műszak",
    "adna az eg oh volna bar": "Adná az ég",
    "oh volna bar": "Adná az ég",
    "ragadd fulon baratom a szinig telt": "Ragadd fülön barátom…",
    "ragadd fulon": "Ragadd fülön barátom…",
    "sza sza szakestelyt tartunk": "Sza-sza-szakestély",
    "sza sza szakestelyt": "Sza-sza-szakestély",
    "sza sza szakestelyt tartunk ma": "Sza-sza-szakestély",
    "keresztelo nota": "balekkeresztelő",
    "balekkereszteloo": "balekkeresztelő",
    "dal az elnokhoz masik forditas": "Dal az Elnökhöz",
    "mit kezdjek en szegeny tatar": "Mit kezdjek én…",
    "mit kezdjek en szegeny": "Mit kezdjek én…",
    "ugy elek mint egy slendrian": "Úgy élek, mint egy schlendrián",
    "ugyelek mint egy schlendrian": "Úgy élek, mint egy schlendrián",
    "schlendrian nota": "Úgy élek, mint egy schlendrián",
    "mind eljenek soka": "Vendégköszöntő",
    "eltessuk kedves oreg pajtasunkat": "Öreg Firma köszöntése",
    "pirzik porzik a soproni utca": "Pirzik, porzik",
    "emeljuk serlegunket": "Emeljük serlegünk",
    "a firma alma": "A Firma álma",
    "a firmakra": "A Firmákra",
    "a bucsu kezdodik": "A búcsúd kezdődik",
    "a leanyvari boszorka": "A leányvári boszorkány",
    "a szemeszter vegen": "Szemeszter végén",
    "a szegeny kantor": "Szegény kántor",
    "rotschil nota": "Rotschild nóta",
    "a pinzgaui svabok": "A pinzgaui sváb",
    "elnokvalaszto": "Elnökválasztó",
    "szep kis varos": "Szép kis város Selmecbánya",
    "imhol a fold ala megyunk": "Imhol a föld alá megyünk",
    "geologus nota": "Geológus nóta",
    "gepeszek gepeszek": "Gépészek, gépészek",
    "meg palinkat": "Pálinkás nóta",
    "egy osi kocsma": "Egy ősi kocsma",
    "a korsomester dala": "A korsómester dala",
    "korhely": "A korhely halála",
    "banyasz pohar": "Bányász poharköszöntő",
    "a ven kaszas forditas": "A vén kaszás",
    "ha a csontos kaszas": "A vén kaszás",
    "n n hogyha elazik": "N. N. a tóban",
    "bumm bumm to": "N. N. a tóban",
    "szuletesnapos nota": "Le fenékig!",
    "t": "Tíz kicsi erdőmester",
    "vivat": "Vivat Bacchus!",
    # Azonos nóták / más fordítások / első sor szerinti címek egyesítése
    "a miskolci egyetemen": "Geológus nóta",
    "hont majd sopron varmegye elado leanyainak dala": "Lehullott a bükkfa erdő…",
    "kohasz nota": "Kovács nóta",
    "boros kocsis": "Elázott holmit szállított…",
    "ej pajtas nyulj poharhoz": "Ragadd fülön barátom…",
    "jojj pajtas": "Ragadd fülön barátom…",
    "jo estet pajtikam": "Jó estét cimbora",
    "eljen o": "Hű cimborák együtt ülünk…",
    "a vendegekre": "Vendégköszöntő",
    "harz hegysegi szozat": "Zöldüljön a fenyőnk",
    "a csardasne lanya": "A Garamon átvonul három diák",
    "bucsu a varostol": "Ím, nyár van már",
    "rondo egy elvadult fickorol": "Ki szégyenét",
    "nota oktatora": "Juppajdé",
    "professzor nota": "Juppajdé",
}

# Ezek a felvételek/címek tudatosan külön maradnak (pl. azonos szavak, más dal)
NO_FUZZY = {"bucsu", "bordal", "erdo", "kocsma"}


def strip_accents(s: str) -> str:
    return "".join(c for c in unicodedata.normalize("NFD", s) if unicodedata.category(c) != "Mn")


def norm(s: str) -> str:
    s = strip_accents(s.lower()).replace("ő", "o").replace("ű", "u")
    s = s.replace("’", "").replace("'", "")
    s = re.sub(r"[^a-z0-9]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def base_norm(s: str) -> str:
    """Zárójeles rész nélküli normalizált cím."""
    return norm(re.sub(r"\(.*?\)", "", s))


def compact(s: str) -> str:
    k = norm(s)
    k = re.sub(r"^(a|az) ", "", k)
    return k.replace(" ", "")


def slugify(s: str) -> str:
    return norm(s).replace(" ", "-")[:60] or "nota"


# ---------------------------------------------------------------- PDF 2023
SECTIONS = {0: "Himnuszok", 12: "Szakestélyek dalai", 35: "Szaknóták",
            75: "További Bursch-nóták", 170: "Egyéb nóták"}

NOTE_FIELD_RE = re.compile(
    r"^(?:Szöveg|Dallam|Megjegyzés|Eredeti|Fordít|Második|Harmadik|Zene|Át[ií]rat|"
    r"Forrás|Gyűjtötte|Alcím|Lejegyezte|A szóló|A kar|\d+\.\s*[Ff]ordítás|\d+\s*:)",
    re.IGNORECASE,
)


def extract_line_and_footnotes(spans, main_size):
    """Összerakja a dalszövegsort úgy, hogy a felső indexes lábjegyzet-számokat
    eltávolítja szóösszeolvadás nélkül, és visszaadja a (sor, {szám: szó}) párt."""
    parts = []
    fn_words = {}
    n = len(spans)
    for idx, s in enumerate(spans):
        txt = s["text"]
        is_fn = s["size"] < main_size - 2 and txt.strip().isdigit()
        if is_fn:
            num = txt.strip()
            # A lábjegyzethez tartozó szó / kifejezés kinyerése a megelőző spanokból
            bi_parts = []
            bold_parts = []
            fallback = ""
            for j in range(idx - 1, -1, -1):
                ps = spans[j]
                pt = ps["text"]
                if "BoldItalic" in ps["font"]:
                    bi_parts.insert(0, pt)
                elif bi_parts:
                    break
                elif "Bold" in ps["font"] and pt.strip():
                    bold_parts.insert(0, pt)
                elif bold_parts:
                    break
                elif pt.strip():
                    if not fallback:
                        fallback = pt.strip()
                    # Rövid rag vagy idézőjel a BoldItalic/Bold kifejezés végén
                    if len(pt.strip()) <= 5 and j > 0 and ("BoldItalic" in spans[j - 1]["font"] or "Bold" in spans[j - 1]["font"]):
                        continue
                    break
            word = "".join(bi_parts).strip() if bi_parts else ("".join(bold_parts).strip() if bold_parts else fallback)
            # Ha a BoldItalic tőhöz közvetlenül rag kapcsolódott (pl. Valhallá + ba -> Valhallába), fűzzük hozzá
            if bi_parts and idx > 0:
                prev_raw = spans[idx - 1]["text"]
                if "BoldItalic" not in spans[idx - 1]["font"] and re.match(r"^[a-záéíóöőúüű’']{1,5}$", prev_raw.strip()):
                    word = word + prev_raw.strip()
            word = word.strip(" ,.;:!?„”\"'()")
            if not bi_parts and not bold_parts and " " in word:
                word = word.split()[-1]
            if word:
                fn_words[num] = word

            # Szóköz megőrzése, ha a lábjegyzet-szám szavak között állt
            prev_ch = parts[-1][-1] if parts and parts[-1] else ""
            next_txt = spans[idx + 1]["text"] if idx + 1 < n else ""
            next_ch = next_txt[0] if next_txt else ""
            had_space = txt.startswith(" ") or txt.endswith(" ")
            needs_space = (
                (had_space or (prev_ch.isalnum() and next_ch.isalnum()))
                and prev_ch not in ("", " ", "(", "„", "“")
                and next_ch not in ("", " ", ",", ".", ";", ":", "!", "?", "”", "’", "'", ")", "-")
            )
            if needs_space:
                parts.append(" ")
        else:
            parts.append(txt)

    line = "".join(parts)
    line = re.sub(r" +([,.;!?]|:(?!//))", r"\1", line)
    line = re.sub(r" {2,}", " ", line).strip()
    return line, fn_words


def parse_pdf2023(pdf_path: Path):
    doc = pymupdf.open(pdf_path)
    songs = []
    cur = None
    section = None
    for pno, page in enumerate(doc):
        if pno in SECTIONS:
            section = SECTIONS[pno]
            continue  # Fejezet-elválasztó oldal bevezető szöveggel – nem dalrész
        if pno >= 237:
            continue  # Üres "Jegyzetek" oldalak a könyv végén

        lines = []
        has_chapter_banner = False
        for b in page.get_text("dict")["blocks"]:
            for l in b.get("lines", []):
                spans = [s for s in l["spans"] if s["text"].strip()]
                if not spans:
                    continue
                main = max(spans, key=lambda s: len(s["text"].strip()))
                if main["size"] >= 30:
                    has_chapter_banner = True
                first_bold = "Bold" in spans[0]["font"]
                lines.append((main["size"], main["font"], l["spans"], l["bbox"][1], first_bold))
        if has_chapter_banner:
            continue

        for size, font, spans, y, first_bold in lines:
            if "OldEnglish" in font or size >= 14:
                continue  # oldalszám, fejezetcím, "Jegyzetek"
            if size >= 11.5 and "Bold" in font:
                t = "".join(s["text"] for s in spans).strip()
                cur = {
                    "title": t,
                    "section": section,
                    "lyrics": [],
                    "notes": [],
                    "fn_words": {},
                    "page": pno + 8,
                    "prev_lyric_pno": None,
                    "prev_lyric_y": None,
                    "prev_lyric_size": None,
                }
                songs.append(cur)
                continue
            if cur is None:
                continue
            # Minden jegyzet/lábjegyzet dőlt (Cambria-Italic / BoldItalic, <= 8pt);
            # a balekkeresztelő prózai dialógusa 8pt álló Cambria -> a dalszöveg része!
            if size < 8.5 and "Italic" in font:
                t = "".join(s["text"] for s in spans).strip()
                cur["notes"].append((t, first_bold))
            else:
                t, fn_w = extract_line_and_footnotes(spans, size)
                cur["fn_words"].update(fn_w)
                if not t:
                    continue
                # Versszak-elválasztás megtartása a PDF sortávolsága alapján
                if (
                    cur["prev_lyric_pno"] == pno
                    and cur["prev_lyric_y"] is not None
                    and (y - cur["prev_lyric_y"]) > (cur["prev_lyric_size"] * 1.48)
                ):
                    if cur["lyrics"] and cur["lyrics"][-1] != "":
                        cur["lyrics"].append("")
                cur["lyrics"].append(t)
                cur["prev_lyric_pno"] = pno
                cur["prev_lyric_y"] = y
                cur["prev_lyric_size"] = size

    out = []
    for s in songs:
        lyr = "\n".join(s["lyrics"]).strip()
        lyr = re.sub(r"\n{3,}", "\n\n", lyr)
        notes = join_notes(s["notes"], s["fn_words"])
        out.append({"title": s["title"].rstrip(" ."), "section": s["section"],
                    "lyrics": lyr, "notes": notes, "page": s["page"]})
    return out


def join_notes(note_items, fn_words):
    """A jegyzetsorokat bekezdésekké fűzi (Szöveg:, Dallam:, Megjegyzés: ...),
    a számozott lábjegyzeteket pedig olvasható szómagyarázattá alakítja."""
    meta_paras = []
    fn_paras = []
    in_fn = False
    for text, first_bold in note_items:
        if not text:
            continue
        m_fn = re.match(r"^(\d+)\s*:\s*(.*)$", text)
        if m_fn:
            in_fn = True
            num, body = m_fn.group(1), m_fn.group(2).strip()
            word = fn_words.get(num, "")
            if word and not body.lower().startswith(word.lower() + ":"):
                label = f"• {word}: {body}"
            else:
                label = f"• {body}"
            fn_paras.append(label)
            continue
        is_new_field = first_bold or bool(NOTE_FIELD_RE.match(text))
        if in_fn and not is_new_field:
            if fn_paras[-1].endswith("-"):
                fn_paras[-1] = fn_paras[-1][:-1] + text
            else:
                fn_paras[-1] += " " + text
            continue
        in_fn = False
        if is_new_field or not meta_paras:
            meta_paras.append(text)
        else:
            if meta_paras[-1].endswith("-"):
                meta_paras[-1] = meta_paras[-1][:-1] + text
            else:
                meta_paras[-1] += " " + text

    parts = []
    if meta_paras:
        parts.append("\n".join(meta_paras))
    if fn_paras:
        parts.append("Szómagyarázat:\n" + "\n".join(fn_paras))
    return "\n\n".join(parts)


# ---------------------------------------------------------------- Ref. normalizálás
def normalize_lyrics_refs(text: str) -> str:
    """Egységesíti a refrénjelöléseket (Ref.: bevezető, Ref. ismétlés) és
    szétválasztja a dalsorokhoz ragadt Ref. jelöléseket."""
    raw_lines = text.splitlines()
    out = []
    seen_ref_body = False

    for idx, raw_line in enumerate(raw_lines):
        line = raw_line.strip()
        if not line:
            out.append("")
            continue

        # 1. 'Ref. ://' (pl. Mit kezdjek én…, Visszapillantás)
        m_end_rep = re.match(r"^(?:Refr?|Refrén)\.?\s*(://.*)$", line, re.IGNORECASE)
        if m_end_rep:
            out.append(f"Ref. {m_end_rep.group(1)}")
            continue

        # 2. Sor eleji Ref/Refr/Ref.: + szöveg
        m_intro = re.match(r"^(?:Refr?|Refrén)\.?\s*:\s*(.+)$", line, re.IGNORECASE)
        if m_intro:
            out.append(f"Ref.: {m_intro.group(1).strip()}")
            seen_ref_body = True
            continue

        # 3. Önálló Ref. / Ref.: / Refr.: / Refr: sor
        if re.match(r"^(?:Refr?|Refrén)\.?\s*:?$", line, re.IGNORECASE):
            # Csak akkor maradjon 'Ref.:', ha még nem szerepelt refrén ÉS közvetlenül (üres sor nélkül) utána jön a refrén szövege
            imm_next = raw_lines[idx + 1].strip() if idx + 1 < len(raw_lines) else ""
            is_heading = (not seen_ref_body) and bool(imm_next) and line.endswith(":")
            if is_heading:
                out.append("Ref.:")
                seen_ref_body = True
            else:
                out.append("Ref.")
            continue

        # 4. 'Ref. <következő versszak első sora>' (pl. A bányászoknál nincsen jobb)
        m_glued = re.match(r"^Ref\.\s+(?!://)(.+)$", line)
        if m_glued and seen_ref_body:
            out.append("Ref.")
            out.append("")
            out.append(m_glued.group(1).strip())
            continue

        # 5. Sor végi ' Ref.' (pl. Dal Ádámról)
        m_trail = re.match(r"^(.+?)\s+Ref\.$", line)
        if m_trail:
            out.append(m_trail.group(1).strip())
            out.append("Ref.")
            continue

        out.append(line)

    # Üres sor a refrénismétlés után, ha közvetlenül új versszak következik
    spaced = []
    for i, ln in enumerate(out):
        spaced.append(ln)
        if ln == "Ref." and i + 1 < len(out) and out[i + 1] != "":
            spaced.append("")

    res = "\n".join(spaced).strip()
    return re.sub(r"\n{3,}", "\n\n", res)


# ---------------------------------------------------------------- Kollegalitás
def koll_text(cell_html: str):
    """HTML cella szövegének tiszta sorbontása (a forrásfájl nyers sortörései nélkül)."""
    s = re.sub(r"[\r\n\t]+", " ", cell_html)
    s = re.sub(r"(?i)<br\s*/?>\s*</p>", "</p>", s)
    s = re.sub(r"(?i)</p>\s*<p[^>]*>", "\n\n", s)
    s = re.sub(r"(?i)<br\s*/?>", "\n", s)
    s = re.sub(r"(?i)</?(?:p|div)[^>]*>", "", s)
    t = html.unescape(re.sub(r"<[^>]+>", "", s)).replace("\xa0", " ")
    return [re.sub(r" +", " ", x).strip() for x in t.split("\n")]


def merge_koll_labels(labels, lines):
    """Összefésüli a bal oldali szólam-oszlopot a jobb oldali dalszöveg-sorokkal.
    Figyelembe veszi a hosszú prózai sorok vizuális sortörését a 474px-es HTML hasábban."""
    out = list(lines)
    # Vizuális sor-leképezés: melyik logikai sor hány vizuális sort foglal el a jobb oszlopban
    has_wrapped_prose = any(len(l) > 72 for l in out)
    visual_to_logical = []
    for idx_l, l in enumerate(out):
        visual_to_logical.append(idx_l)
        if has_wrapped_prose and len(l) > 72:
            extra_wraps = (len(l) - 1) // 65
            for _ in range(extra_wraps):
                visual_to_logical.append(idx_l)

    used_indices = set()
    for i, lab in enumerate(labels):
        if not lab:
            continue
        mapped = visual_to_logical[i] if (has_wrapped_prose and i < len(visual_to_logical)) else i
        target = None
        if 0 <= mapped < len(out) and out[mapped] and mapped not in used_indices and not out[mapped].startswith("("):
            target = mapped
        else:
            candidates = []
            for delta in range(1, 8):
                for cand in (mapped - delta, mapped + delta):
                    if 0 <= cand < len(out) and out[cand] and cand not in used_indices and not out[cand].startswith("("):
                        is_para_start = cand == 0 or not out[cand - 1]
                        candidates.append((0 if is_para_start else 1, delta, cand))
            if candidates:
                candidates.sort()
                target = candidates[0][2]
        if target is not None:
            out[target] = f"{lab} {out[target]}".strip()
            used_indices.add(target)
    return out


def parse_kollegalitas(koll_dir: Path):
    idx = (koll_dir / "index.html").read_text(encoding="utf-8")
    titles = {}
    for href, label in re.findall(r'href="nota/([^"]+)"[^>]*>(.*?)</a>', idx):
        titles[href] = html.unescape(re.sub(r"<[^>]+>", "", label)).strip().rstrip(".")
    out = []
    for f in sorted((koll_dir / "nota").glob("*.html")):
        raw = f.read_bytes()
        try:
            t = raw.decode("utf-8")
        except UnicodeDecodeError:
            t = raw.decode("cp1250", errors="replace")
        title = titles.get(f.name) or titles.get(f.name.replace("%20", " "))
        if not title:
            m = re.search(r"(?is)<title>(.*?)</title>", t)
            title = html.unescape(m.group(1)).strip() if m else f.stem.replace("_", " ")

        imgs = [m for m in re.findall(r'(?i)<img[^>]+src="([^"]+)"', t)]
        related = re.findall(r'(?i)<a href="([^"]+\.html)"[^>]*>(.*?)</a>', t)
        blocks = []

        # Soronként (<tr>) dolgozzuk fel, így a kép melletti feliratok ("Egy másik változat:") nem keverednek a szövegbe
        rows = re.findall(r"(?is)<tr[^>]*>(.*?)</tr>", t)
        for row in rows:
            if re.search(r"(?i)<img", row):
                continue
            cells = re.findall(r"(?is)<td([^>]*)>(.*?)</td>", row)
            prev_labels = None
            for attrs, body in cells:
                lines = koll_text(body)
                nonempty = [l for l in lines if l]
                if not nonempty:
                    continue
                plain = " ".join(nonempty)
                # Kereszthivatkozó lábléc ("Másik fordítása: ...") kihagyása
                if re.search(r"(?i)másik fordítás", plain) and len(plain) < 160:
                    continue
                # Az oldal tetején ismételt puszta dalcím kihagyása
                if len(nonempty) == 1 and norm(nonempty[0]) == norm(title):
                    continue
                if all(len(l) <= 14 and l.endswith(":") for l in nonempty):
                    prev_labels = lines
                    continue
                if prev_labels:
                    lines = merge_koll_labels(prev_labels, lines)
                    prev_labels = None
                txt = "\n".join(lines).strip()
                txt = re.sub(r"\n{3,}", "\n\n", txt)
                if txt:
                    blocks.append(txt)

        gif_paths = []
        for src in imgs:
            p = (koll_dir / "nota" / src.replace("%20", " ")).resolve()
            if p.exists():
                gif_paths.append(p)
        out.append({"title": title, "lyrics": "\n\n".join(blocks), "sheets": gif_paths,
                    "file": f.name, "related": [r[0] for r in related]})
    return out


VARIANT_HEADER_RE = re.compile(
    r"^(Másik fordítás|Második fordítás|Harmadik fordítás|\d+\.\s*versszak\s+másik\s+fordítása)\s*:\s*(.*)$",
    re.IGNORECASE,
)

KOLL_VARIANT_HEADER_RE = re.compile(
    r"^\(\s*(Másik szöveg|Másik szövegváltozat)\s*:?\s*\)$",
    re.IGNORECASE,
)


def split_lyric_variants(text: str, base_source: str, is_koll: bool = False):
    """Szétválasztja a fő dalszöveget és a benne szereplő alternatív szövegváltozatokat.

    Visszatérési érték: [{"source": ..., "text": ...}, ...] lista.
    """
    header_re = KOLL_VARIANT_HEADER_RE if is_koll else VARIANT_HEADER_RE
    main_lines = []
    variants = []
    cur_label = None
    cur_lines = []
    has_numbered = False

    for line in text.splitlines():
        m = header_re.match(line.strip())
        if m:
            if cur_label is not None and any(l.strip() for l in cur_lines):
                variants.append({"source": cur_label, "text": "\n".join(cur_lines).strip()})
            if is_koll:
                cur_label = f"{SRC_KOLL} – Másik változat"
            else:
                head = m.group(1).strip()
                extra = m.group(2).strip()
                head_low = head.lower()
                if extra:
                    cur_label = f"{base_source} – {extra}"
                elif "második" in head_low:
                    has_numbered = True
                    cur_label = f"{base_source} – 2. változat"
                elif "harmadik" in head_low:
                    has_numbered = True
                    cur_label = f"{base_source} – 3. változat"
                elif "versszak" in head_low:
                    vsz = re.match(r"(\d+\.)", head_low)
                    vsz_txt = f"{vsz.group(1)} versszak" if vsz else "Versszak"
                    cur_label = f"{base_source} – {vsz_txt} (másik változat)"
                else:
                    cur_label = f"{base_source} – Másik változat"
            cur_lines = []
        elif cur_label is not None:
            cur_lines.append(line)
        else:
            main_lines.append(line)

    if cur_label is not None and any(l.strip() for l in cur_lines):
        variants.append({"source": cur_label, "text": "\n".join(cur_lines).strip()})

    out = []
    main_text = "\n".join(main_lines).strip()
    if main_text:
        main_label = f"{base_source} – 1. változat" if has_numbered else base_source
        out.append({"source": main_label, "text": normalize_lyrics_refs(main_text)})
    for v in variants:
        out.append({"source": v["source"], "text": normalize_lyrics_refs(v["text"])})
    return out


# ---------------------------------------------------------------- összerendelés
class Catalog:
    def __init__(self):
        self.songs = []
        self.by_key = {}

    def keys_for(self, title):
        ks = {norm(title), base_norm(title), compact(title), compact(re.sub(r"\(.*?\)", "", title))}
        return {k for k in ks if k}

    def add(self, song):
        song.setdefault("lyricsVersions", [])
        song.setdefault("sheets", [])
        song.setdefault("recordings", [])
        song.setdefault("notes", "")
        song.setdefault("section", None)
        song.setdefault("altTitles", [])
        self.songs.append(song)
        self.index(song, song["title"])
        return song

    def index(self, song, title):
        for k in self.keys_for(title):
            self.by_key.setdefault(k, [])
            if song not in self.by_key[k]:
                self.by_key[k].append(song)

    def compatible(self, query, cand_title):
        """"Gépész Himnusz (miskolci)" != "Gépész Himnusz (dunaújvárosi)" és
        "Bölcsész Himnusz" != "Bölcsész Himnusz (dunaújvárosi)"."""
        city_tags = ("dunaujvaros", "miskolc", "sopron", "selmec")
        qp = [norm(x) for x in re.findall(r"\((.*?)\)", query)]
        cp = [norm(x) for x in re.findall(r"\((.*?)\)", cand_title)]
        if qp and cp:
            a, b = qp[-1], cp[-1]
            return a == b or a.startswith(b) or b.startswith(a)
        if qp and any(qp[-1].startswith(c) for c in city_tags) and not cp:
            return False
        return True

    def find(self, title, fuzzy=True, first_lines=False, use_alias=True):
        variants = [title]
        m = re.match(r"^(.*?)\((.*?)\)\s*$", title)
        if m:
            variants += [m.group(1), m.group(2)]
        for v in variants if use_alias else []:
            a = ALIASES.get(norm(v)) or ALIASES.get(base_norm(v))
            if a:
                r = self.find(a, fuzzy=False, use_alias=False)
                if r:
                    return r
        # 1. Pontos teljes normalizált egyezés előnyben (pl. "Bölcsész Himnusz (dunaújvárosi)")
        exact_k = norm(title)
        if exact_k in self.by_key:
            ok = [s for s in self.by_key[exact_k] if norm(s["title"]) == exact_k]
            if ok:
                return ok
        for v in variants:
            for k in self.keys_for(v):
                if k in self.by_key:
                    ok = [s for s in self.by_key[k] if self.compatible(title, s["title"])]
                    if ok:
                        return ok
        if not fuzzy or norm(title) in NO_FUZZY or "himnusz" in norm(title):
            return []
        best, best_score = None, 0.0
        for v in variants:
            cv = compact(re.sub(r"[…]|\.\.\.", "", v))
            if len(cv) < 5:
                continue
            for s in self.songs:
                for t in [s["title"]] + s["altTitles"]:
                    ct = compact(re.sub(r"\(.*?\)", "", t))
                    if not ct:
                        continue
                    score = difflib.SequenceMatcher(None, cv, ct).ratio()
                    if len(cv) >= 10 and len(ct) >= 10 and (ct.startswith(cv) or cv.startswith(ct)):
                        score = max(score, 0.9)
                    if score > best_score:
                        best, best_score = s, score
        if best_score >= 0.86:
            return [best]
        if first_lines:
            # felvétel címe = a dal kezdősora?
            for v in variants:
                cv = compact(re.sub(r"[…]|\.\.\.", "", v))
                if len(cv) < 10:
                    continue
                for s in self.songs:
                    for lv in s["lyricsVersions"]:
                        first = next((l for l in lv["text"].split("\n") if l.strip()), "")
                        first = re.sub(r"^(Szóló|Kar|Ref\.?)\s*:\s*", "", first)
                        if compact(first).startswith(cv):
                            return [s]
        return []


def extract_musicxml_lyrics(path: Path) -> str:
    """Összefűzi a MusicXML szótagjait sorokra bontott dalszöveggé."""
    tree = ET.parse(path)
    verses = {}
    for note in tree.iter("note"):
        for lyr in note.findall("lyric"):
            num = lyr.get("number", "1")
            txt = lyr.findtext("text") or ""
            syl = lyr.findtext("syllabic") or "single"
            if not txt:
                continue
            buf = verses.setdefault(num, [])
            if syl in ("middle", "end") and buf:
                buf[-1] += txt
            else:
                buf.append(txt)
    lines = []
    for num in sorted(verses, key=lambda x: int(x) if x.isdigit() else 99):
        text = " ".join(verses[num])
        text = re.sub(r"\s+([,.;:!?])", r"\1", text)
        # Verssorok tördelése pontosvesszőnél, mondatvégnél és verssor-kezdő nagybetűs vesszőnél (idézeten kívül)
        text = re.sub(r"([.;!?])\s+(?=[A-ZÁÉÍÓÖŐÚÜŰ„\"])", r"\1\n", text)
        text = re.sub(r"(?<=[^\"„]{10}),\s+(?=[A-ZÁÉÍÓÖŐÚÜŰ])", ",\n", text)
        lines.append(text.strip())
    return "\n\n".join(lines)


def save_kotta_webp(src: Path, dst: Path):
    """Kottaképek konvertálása WebP-re: GIF/PNG -> veszteségmentes (éles vonalak), JPG -> lossy q=70."""
    im = Image.open(src).convert("RGB")
    if src.suffix.lower() in (".jpg", ".jpeg"):
        im.save(dst, "WEBP", quality=70, method=6)
    else:
        im.save(dst, "WEBP", lossless=True, quality=80, method=4)


def main():
    parser = argparse.ArgumentParser(description="Selmeci Nóták katalógus felépítése")
    parser.add_argument("--sources", default=os.environ.get("SELMEC_SOURCES_DIR", ""),
                        help="Forrásmappa elérési útja (vagy SELMEC_SOURCES_DIR környezeti változó)")
    args = parser.parse_args()
    if not args.sources:
        parser.error("Add meg a forrásmappát (--sources <mappa> vagy SELMEC_SOURCES_DIR)!")

    sources_dir = Path(args.sources)
    pdf2023 = sources_dir / "Nóták 2023.pdf"
    koll_dir = sources_dir / "notázás" / "Kollegalitas_Dunaujvaros_Kottas_Daljegyzet"
    kottak_jpg = sources_dir / "Nóták" / "Kották"

    cat = Catalog()

    pdf_songs = parse_pdf2023(pdf2023)
    print("PDF dalok:", len(pdf_songs))
    for p in pdf_songs:
        # Két PDF-dal csak kifejezett ALIAS esetén olvadjon egybe (pl. Harz-hegységi szózat -> Zöldüljön a fenyőnk),
        # nehogy két eltérő dal (pl. Firmaköszöntő vs. Firma köszöntő) tévesen összevonódjon!
        alias_target = ALIASES.get(norm(p["title"])) or ALIASES.get(base_norm(p["title"]))
        existing = cat.find(alias_target, fuzzy=False, use_alias=False) if alias_target else []
        if existing:
            s = existing[0]
            if norm(p["title"]) != norm(s["title"]) and p["title"] not in s["altTitles"]:
                s["altTitles"].append(p["title"])
                cat.index(s, p["title"])
            s["lyricsVersions"].extend(split_lyric_variants(p["lyrics"], f"{SRC_PDF} ({p['title']})"))
            if p["notes"] and p["notes"] not in s["notes"]:
                s["notes"] = (s["notes"] + "\n\n" + p["notes"]).strip()
            continue
        s = cat.add({"title": p["title"], "section": p["section"], "notes": p["notes"],
                     "pdfPage": p["page"]})
        s["lyricsVersions"].extend(split_lyric_variants(p["lyrics"], SRC_PDF))

    # Kiegészítő nóták (pl. Dunaújvárosi Bölcsész Himnusz, Tavaszi szél)
    if EXTRA_SONGS_FILE.exists():
        extra_defs = json.loads(EXTRA_SONGS_FILE.read_text(encoding="utf-8"))
        for ex in extra_defs:
            s = cat.add({
                "title": ex["title"],
                "section": ex.get("section", "Egyéb nóták"),
                "notes": ex.get("notes", ""),
                "altTitles": list(ex.get("altTitles", [])),
            })
            for alt in s["altTitles"]:
                cat.index(s, alt)
            for lv in ex.get("lyrics", []):
                s["lyricsVersions"].append({
                    "source": lv["source"],
                    "text": normalize_lyrics_refs(lv["text"]),
                })

    shutil.rmtree(KOTTA_OUT, ignore_errors=True)
    KOTTA_OUT.mkdir(parents=True)

    koll = parse_kollegalitas(koll_dir)
    print("Kollegalitás dalok:", len(koll))
    koll_by_file = {}
    kotta_jobs = []
    for k in koll:
        # A Kollegalitás eredeti oldalán az oh_volna_bar.html hibásan az 1848 szövegét tartalmazza
        if k["file"].lower() == "oh_volna_bar.html":
            continue
        # Az a_praeses_dala.html tartalma valójában a "Dal az Elnökhöz" ("Cimbora most rád köszöntjük...")
        fname = k["file"].lower()
        lookup_title = "Dal az Elnökhöz" if fname == "a_praeses_dala.html" else k["title"]
        found = cat.find(lookup_title)
        if found:
            s = found[0]
            if norm(k["title"]) != norm(s["title"]) and fname != "a_praeses_dala.html" and k["title"] not in s["altTitles"]:
                s["altTitles"].append(k["title"])
                cat.index(s, k["title"])
        else:
            s = cat.add({"title": k["title"], "section": "Kollegalitás daljegyzet"})
        koll_by_file[k["file"]] = s
        if k["lyrics"]:
            if fname == "a_praeses_dala.html":
                src_label = f"{SRC_KOLL} – 1. változat"
            elif fname == "dal_az_elnokhoz.html":
                src_label = f"{SRC_KOLL} – 2. változat"
            elif norm(k["title"]) != norm(s["title"]):
                src_label = f"{SRC_KOLL} – {k['title']}"
            else:
                src_label = SRC_KOLL
            s["lyricsVersions"].extend(split_lyric_variants(k["lyrics"], src_label, is_koll=True))
        for g in k["sheets"]:
            ghash = hashlib.sha1(g.read_bytes()).hexdigest()
            if any(sh.get("_hash") == ghash for sh in s["sheets"]):
                continue
            name = f"koll_{g.stem}.webp"
            kotta_jobs.append((g, KOTTA_OUT / name))
            s["sheets"].append({"file": f"kotta/{name}", "source": SRC_KOLL, "_hash": ghash})

    for j in sorted(kottak_jpg.glob("*.jpg")):
        jt = {"Bányász pohár": "Bányász pohárköszöntő"}.get(j.stem, j.stem)
        found = cat.find(j.stem)
        s = found[0] if found else cat.add({"title": jt, "section": "Szaknóták"})
        name = f"notak_{slugify(j.stem)}.webp"
        kotta_jobs.append((j, KOTTA_OUT / name))
        s["sheets"].insert(0, {"file": f"kotta/{name}", "source": SRC_SHEET_COLLECTION})
        if j.stem == "Bányász pohár" and not s["lyricsVersions"]:
            mxml = MXML_DIR / "banyasz_poharkoszonto.musicxml"
            if not mxml.exists():
                mxml = sources_dir / "Nóták" / "Musicxml" / "Banyasz_poharkoszonto.musicxml"
            if mxml.exists():
                s["lyricsVersions"].append({
                    "source": SRC_SHEET_COLLECTION,
                    "text": extract_musicxml_lyrics(mxml),
                })

    unique_jobs = {dst: src for src, dst in kotta_jobs}
    with ThreadPoolExecutor(max_workers=8) as ex:
        list(ex.map(lambda item: save_kotta_webp(item[1], item[0]), unique_jobs.items()))
    kotta_mb = sum(p.stat().st_size for p in KOTTA_OUT.glob("*.webp")) / 1024 / 1024
    print(f"Kották WebP-re konvertálva: {len(unique_jobs)} db ({kotta_mb:.2f} MB)")

    # felvételek
    recs = json.loads((WORK / "recordings.json").read_text(encoding="utf-8"))
    unmatched = []
    for r in recs:
        # A Soproni.zip "A Praeses Dala" felvétele valójában a "Dal az Elnökhöz" ("Cimbora, most rád köszöntjük...")
        if r.get("id") == "afa2eea40eac" or (r.get("artist") == "Sopron" and norm(r["title"]) == "a praeses dala"):
            found = cat.find("Dal az Elnökhöz", fuzzy=False, use_alias=False)
        elif r.get("songTitle"):
            found = cat.find(r["songTitle"], fuzzy=False, use_alias=False)
        else:
            found = cat.find(r["title"], first_lines=True)
        if not found:
            unmatched.append(r)
            continue
        for s in found[:1]:
            s["recordings"].append(r)
            if norm(r["title"]) == "szuletesnapos nota" and "Születésnapos nóta" not in s["altTitles"]:
                s["altTitles"].append("Születésnapos nóta")
    extra = Catalog()
    for r in unmatched:
        canon = ALIASES.get(norm(r["title"])) or ALIASES.get(base_norm(r["title"])) or r["title"]
        f = extra.find(canon, fuzzy=True)
        if f:
            f[0]["recordings"].append(r)
        else:
            extra.add({"title": canon, "section": "Csak felvétel", "recordings": [r]})
    for s in extra.songs:
        cat.songs.append(s)
    print("Felvétel nélkül párosítva:", len(unmatched), "->", len(extra.songs), "új dal")

    # Hangfelvételek és közösségi kiegészítések alapján hozzáadott szövegváltozatok
    songs_by_norm = {norm(s["title"]): s for s in cat.songs}
    for lyrics_file, label in (
        (AUDIO_LYRICS_FILE, "Hangalapú szövegváltozatok"),
        (EXTRA_LYRICS_FILE, "Kiegészítő szövegváltozatok"),
    ):
        if not lyrics_file.exists():
            continue
        extra_l_defs = json.loads(lyrics_file.read_text(encoding="utf-8"))
        added_count = 0
        for entry in extra_l_defs:
            target_song = songs_by_norm.get(norm(entry["title"]))
            if not target_song:
                raise KeyError(f"{lyrics_file.name}: nem található dal: {entry['title']}")
            if entry.get("section"):
                target_song["section"] = entry["section"]
            if entry.get("notes") and not target_song.get("notes"):
                target_song["notes"] = entry["notes"]
            for alt in entry.get("altTitles", []):
                if alt not in target_song["altTitles"]:
                    target_song["altTitles"].append(alt)
            for lv in entry.get("lyrics", []):
                target_song["lyricsVersions"].append({
                    "source": lv["source"],
                    "text": normalize_lyrics_refs(lv["text"]),
                })
                added_count += 1
        print(f"{label} hozzáadva: {added_count} db ({len(extra_l_defs)} dalhoz)")

    # valódi duplikátumok kiszűrése (azonos forrásfájl / csak ID3 tag-ben eltérő másolat)
    def rec_priority(r):
        # előnyben a konkrétabb album/előadó
        bad = 1 if r["album"] == "Selmeci dalok" else 0
        return (bad, r["artist"], r["album"], r["title"])

    for s in cat.songs:
        uniq = []
        for r in sorted(s["recordings"], key=rec_priority):
            is_dup = any(
                abs(u["duration"] - r["duration"]) < 0.25
                and abs(u["srcSize"] - r["srcSize"]) < 4096
                for u in uniq
            )
            if is_dup:
                continue
            uniq.append(dict(r))
        # Ha egy dalhoz több azonos nevű közösségi felvétel van (pl. rövid és teljes változat),
        # különböztessük meg őket a hosszuk/változatuk szerint
        same_key = {}
        for u in uniq:
            k = (u["artist"], u["album"], u["title"].lower())
            same_key.setdefault(k, []).append(u)
        for group in same_key.values():
            if len(group) > 1:
                group.sort(key=lambda x: x["duration"])
                for idx_g, u in enumerate(group, 1):
                    u["title"] = f"{u['title']} ({idx_g}. változat)"
        s["recordings"] = uniq

    # fel nem használt audio fájlok törlése az assets-ből, hogy ne hizlalja az APK-t
    used_audio = {r["file"].split("/")[-1] for s in cat.songs for r in s["recordings"]}
    audio_dir = ASSETS / "audio"
    if audio_dir.exists():
        removed = 0
        for f in audio_dir.glob("*.ogg"):
            if f.name not in used_audio:
                f.unlink()
                removed += 1
        if removed:
            print(f"Felesleges duplikált hangfájl törölve: {removed}")

    # kimenet
    used_ids = set()
    out = []
    for s in cat.songs:
        sid = slugify(s["title"])
        base, n = sid, 2
        while sid in used_ids:
            sid, n = f"{base}-{n}", n + 1
        used_ids.add(sid)
        search = " ".join({norm(s["title"]), *[norm(t) for t in s["altTitles"]]})
        first = ""
        if s["lyricsVersions"]:
            first = next((l for l in s["lyricsVersions"][0]["text"].split("\n") if l.strip()), "")
            search += " " + norm(" ".join(lv["text"] for lv in s["lyricsVersions"]))
        out.append({
            "id": sid,
            "title": s["title"],
            "altTitles": s["altTitles"],
            "section": s["section"] or "Egyéb",
            "firstLine": first,
            "notes": s["notes"],
            "lyrics": s["lyricsVersions"],
            "sheets": [{"file": sh["file"], "source": sh["source"]} for sh in s["sheets"]],
            "recordings": [{"file": r["file"], "title": r["title"], "album": r["album"],
                            "artist": r["artist"], "duration": r["duration"]}
                           for r in s["recordings"]],
            "search": search,
        })
    out.sort(key=lambda s: strip_accents(s["title"].lower()).lstrip("„\"'!¡ "))
    (ASSETS / "catalog.json").write_text(
        json.dumps({"version": 1, "songs": out}, ensure_ascii=False, separators=(",", ":")),
        encoding="utf-8")

    # riport
    n_l = sum(1 for s in out if s["lyrics"])
    n_k = sum(1 for s in out if s["sheets"])
    n_r = sum(1 for s in out if s["recordings"])
    n_rec = sum(len(s["recordings"]) for s in out)
    print(f"Összesen {len(out)} nóta | szöveg: {n_l} | kotta: {n_k} | hang: {n_r} ({n_rec} felvétel)")
    with open(WORK / "match_report.txt", "w", encoding="utf-8") as fh:
        for s in out:
            fh.write(f"{s['title']}  [{s['section']}] L{len(s['lyrics'])} K{len(s['sheets'])} "
                     f"R{len(s['recordings'])}\n")
            for r in s["recordings"]:
                fh.write(f"     ♪ {r['title']}  — {r['artist']} / {r['album']}\n")
            for t in s["altTitles"]:
                fh.write(f"     = {t}\n")


if __name__ == "__main__":
    main()
