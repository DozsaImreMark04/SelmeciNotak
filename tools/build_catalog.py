"""2. lépés: felépíti az app katalógusát (assets/catalog.json + assets/kotta/*).

Források:
  * Selmec/Nóták 2023.pdf                       -> szöveg, megjegyzés, kategória
  * notázás/Kollegalitas_Dunaujvaros_..._Daljegyzet -> kotta (GIF) + szöveg
  * Selmec/Nóták/Kották/*.jpg                   -> kotta
  * tools/_work/recordings.json (prepare_audio)   -> felvételek
Futtatás:  python tools/build_catalog.py
"""
import difflib
import hashlib
import html
import json
import re
import shutil
import sys
import unicodedata
import xml.etree.ElementTree as ET
from pathlib import Path

import pymupdf

sys.stdout.reconfigure(encoding="utf-8")

ROOT = Path(__file__).resolve().parent.parent
WORK = ROOT / "tools" / "_work"
ASSETS = ROOT / "app" / "src" / "main" / "assets"
KOTTA_OUT = ASSETS / "kotta"
SELMEC = Path(r"C:\Users\dozsa\Desktop\mappák\Selmec")
PDF2023 = SELMEC / "Nóták 2023.pdf"
KOLL = SELMEC / "notázás" / "Kollegalitas_Dunaujvaros_Kottas_Daljegyzet"
KOTTAK_JPG = SELMEC / "Nóták" / "Kották"

SRC_PDF = "Nóták 2023 daloskönyv"
SRC_KOLL = "Kollegalitás Asztaltársaság (Dunaújváros) daljegyzet"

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
    "nota oktatora": "Nóta, oktatóra",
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
    "nota oktatora": "Professzor nóta",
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


def parse_pdf2023():
    doc = pymupdf.open(PDF2023)
    songs = []
    cur = None
    section = None
    for pno, page in enumerate(doc):
        if pno in SECTIONS:
            section = SECTIONS[pno]
        lines = []
        for b in page.get_text("dict")["blocks"]:
            for l in b.get("lines", []):
                spans = [s for s in l["spans"] if s["text"].strip()]
                if not spans:
                    continue
                main = max(spans, key=lambda s: len(s["text"].strip()))
                # lábjegyzet-számok (felső index) eldobása a dalszövegből
                text = "".join(s["text"] for s in l["spans"]
                               if not (s["size"] < main["size"] - 2 and s["text"].strip().isdigit()))
                lines.append((main["size"], main["font"], text.rstrip(), l["bbox"][1]))
        for size, font, text, y in lines:
            t = text.strip()
            if "OldEnglish" in font or size >= 14:
                continue  # oldalszám, fejezetcím, "Jegyzetek"
            if size >= 11.5 and "Bold" in font:
                cur = {"title": t, "section": section, "lyrics": [], "notes": [], "page": pno + 8}
                songs.append(cur)
                continue
            if cur is None:
                continue
            if size < 8.5:
                cur["notes"].append(t)
            else:
                if cur["notes"]:
                    # megjegyzés után jövő szöveg: pl. "Másik fordítás:" blokk
                    cur["lyrics"].append("")
                    cur["notes"].append("")
                cur["lyrics"].append(t)
        # oldal vége
    out = []
    for s in songs:
        lyr = "\n".join(s["lyrics"]).strip()
        lyr = re.sub(r"\n{3,}", "\n\n", lyr)
        notes = join_notes(s["notes"])
        out.append({"title": s["title"].rstrip(" ."), "section": s["section"],
                    "lyrics": lyr, "notes": notes, "page": s["page"]})
    return out


def join_notes(lines):
    """A 7 pt-os jegyzetsorokat bekezdésekké fűzi (Szöveg:, Dallam:, Megjegyzés: ...)."""
    paras = []
    for l in lines:
        if not l:
            continue
        if re.match(r"^(Szöveg|Dallam|Megjegyzés|Eredeti|Fordítás|Második|Harmadik|Zene|Átirat|Forrás)", l) \
                or not paras:
            paras.append(l)
        else:
            if paras[-1].endswith("-"):
                paras[-1] = paras[-1][:-1] + l
            else:
                paras[-1] += " " + l
    return "\n".join(paras)


# ---------------------------------------------------------------- Kollegalitás
def koll_text(cell_html: str):
    cell_html = re.sub(r"(?i)<br\s*/?>", "\n", cell_html)
    cell_html = re.sub(r"(?i)</p>\s*<p[^>]*>", "\n\n", cell_html)
    t = html.unescape(re.sub(r"<[^>]+>", "", cell_html))
    lines = [re.sub(r"\s+", " ", x).strip() for x in t.split("\n")]
    return lines


def parse_kollegalitas():
    idx = (KOLL / "index.html").read_text(encoding="utf-8")
    titles = {}
    for href, label in re.findall(r'href="nota/([^"]+)"[^>]*>(.*?)</a>', idx):
        titles[href] = html.unescape(re.sub(r"<[^>]+>", "", label)).strip().rstrip(".")
    out = []
    for f in sorted((KOLL / "nota").glob("*.html")):
        raw = f.read_bytes()
        try:
            t = raw.decode("utf-8")
        except UnicodeDecodeError:
            t = raw.decode("cp1250", errors="replace")
        imgs = [m for m in re.findall(r'(?i)<img[^>]+src="([^"]+)"', t)]
        cells = re.findall(r"(?is)<td([^>]*)>(.*?)</td>", t)
        blocks = []
        related = re.findall(r'(?i)<a href="([^"]+\.html)"[^>]*>(.*?)</a>', t)
        prev_labels = None
        for attrs, body in cells:
            if re.search(r"(?i)<img", body) or re.search(r"(?i)<a href", body):
                continue
            lines = koll_text(body)
            nonempty = [l for l in lines if l]
            if not nonempty:
                continue
            if all(len(l) <= 14 and l.endswith(":") for l in nonempty):
                prev_labels = lines
                continue
            if prev_labels:
                merged = []
                for i, l in enumerate(lines):
                    lab = prev_labels[i] if i < len(prev_labels) else ""
                    merged.append(f"{lab} {l}".strip() if lab and l else l)
                lines = merged
                prev_labels = None
            txt = "\n".join(lines).strip()
            txt = re.sub(r"\n{3,}", "\n\n", txt)
            if txt:
                blocks.append(txt)
        title = titles.get(f.name) or titles.get(f.name.replace("%20", " "))
        if not title:
            m = re.search(r"(?is)<title>(.*?)</title>", t)
            title = html.unescape(m.group(1)).strip() if m else f.stem.replace("_", " ")
        gif_paths = []
        for src in imgs:
            p = (KOLL / "nota" / src.replace("%20", " ")).resolve()
            if p.exists():
                gif_paths.append(p)
        out.append({"title": title, "lyrics": "\n\n".join(blocks), "sheets": gif_paths,
                    "file": f.name, "related": [r[0] for r in related]})
    return out


# Kollegalitás fájlok, amelyek egy nóta alternatív fordítását tartalmazzák (külön Fordítás fülbe kerülnek)
KOLL_TRANSLATION_FILES = {
    "boros_kocsis.html",
    "eljen_o.html",
    "jo_estet_pajtikam.html",
    "bumm-bumm_to.html",
    "ej_pajtas_nyulj_poharhoz.html",
    "a_vendegekre.html",
    "dal_az_elnokhoz.html",  # "Élj sokáig hű pajtásom" -> a Dal az Elnökhöz 2. fordítása
}

TRANS_HEADER_RE = re.compile(
    r"^(Másik fordítás|Második fordítás|Harmadik fordítás|\d+\.\s*versszak\s+másik\s+fordítása)\s*:\s*(.*)$",
    re.IGNORECASE,
)


def split_translations(text: str, base_source: str):
    """Szétválasztja a fő dalszöveget és a benne szereplő alternatív fordításokat."""
    main_lines = []
    translations = []
    cur_label = None
    cur_lines = []

    for line in text.splitlines():
        m = TRANS_HEADER_RE.match(line.strip())
        if m:
            if cur_label is not None and any(l.strip() for l in cur_lines):
                translations.append({"source": cur_label, "text": "\n".join(cur_lines).strip()})
            head = m.group(1).strip()
            extra = m.group(2).strip()
            head_low = head.lower()
            if extra:
                cur_label = f"{extra} ({base_source})"
            elif "második" in head_low:
                cur_label = f"Visszaitatás 1. ({base_source})"
            elif "harmadik" in head_low:
                cur_label = f"Visszaitatás 2. ({base_source})"
            elif "versszak" in head_low:
                vsz = re.match(r"(\d+\.)", head_low)
                cur_label = f"{vsz.group(1) if vsz else ''} versszak – Visszaitatás ({base_source})".strip()
            else:
                cur_label = f"Visszaitatás ({base_source})"
            cur_lines = []
        elif cur_label is not None:
            cur_lines.append(line)
        else:
            main_lines.append(line)

    if cur_label is not None and any(l.strip() for l in cur_lines):
        translations.append({"source": cur_label, "text": "\n".join(cur_lines).strip()})

    return "\n".join(main_lines).strip(), translations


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
        song.setdefault("translations", [])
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
        """"Gépész Himnusz (miskolci)" != "Gépész Himnusz (dunaújvárosi)"."""
        qp = re.findall(r"\((.*?)\)", query)
        cp = re.findall(r"\((.*?)\)", cand_title)
        if qp and cp:
            a, b = norm(qp[-1]), norm(cp[-1])
            return a == b or a.startswith(b) or b.startswith(a)
        return True

    def find(self, title, fuzzy=True, first_lines=False, use_alias=True):
        cands = []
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
        text = re.sub(r"([.!?])\s+", r"\1\n", text)
        lines.append(text.strip())
    return "\n\n".join(lines)


def main():
    cat = Catalog()

    pdf_songs = parse_pdf2023()
    print("PDF dalok:", len(pdf_songs))
    for p in pdf_songs:
        main_lyr, trans = split_translations(p["lyrics"], "Nóták 2023")
        existing = cat.find(p["title"], fuzzy=False)
        if existing:
            s = existing[0]
            if norm(p["title"]) != norm(s["title"]) and p["title"] not in s["altTitles"]:
                s["altTitles"].append(p["title"])
                cat.index(s, p["title"])
            if main_lyr:
                s["lyricsVersions"].append({"source": f"{SRC_PDF} ({p['title']})", "text": main_lyr})
            s["translations"].extend(trans)
            if p["notes"] and p["notes"] not in s["notes"]:
                s["notes"] = (s["notes"] + "\n\n" + p["notes"]).strip()
            continue
        s = cat.add({"title": p["title"], "section": p["section"], "notes": p["notes"],
                     "pdfPage": p["page"]})
        if main_lyr:
            s["lyricsVersions"].append({"source": SRC_PDF, "text": main_lyr})
        s["translations"].extend(trans)

    shutil.rmtree(KOTTA_OUT, ignore_errors=True)
    KOTTA_OUT.mkdir(parents=True)

    koll = parse_kollegalitas()
    print("Kollegalitás dalok:", len(koll))
    koll_by_file = {}
    for k in koll:
        # A Kollegalitás eredeti oldalán az oh_volna_bar.html hibásan az 1848 szövegét tartalmazza
        if k["file"].lower() == "oh_volna_bar.html":
            continue
        # Az a_praeses_dala.html tartalma valójában a "Dal az Elnökhöz" ("Cimbora most rád köszöntjük...")
        lookup_title = "Dal az Elnökhöz" if k["file"].lower() == "a_praeses_dala.html" else k["title"]
        found = cat.find(lookup_title)
        if found:
            s = found[0]
            if norm(k["title"]) != norm(s["title"]) and k["file"].lower() != "a_praeses_dala.html" and k["title"] not in s["altTitles"]:
                s["altTitles"].append(k["title"])
                cat.index(s, k["title"])
        else:
            s = cat.add({"title": k["title"], "section": "Kollegalitás daljegyzet"})
        koll_by_file[k["file"]] = s
        if k["lyrics"]:
            if k["file"].lower() in KOLL_TRANSLATION_FILES:
                lbl = "Visszaitatás (Kollegalitás)" if k["file"].lower() == "dal_az_elnokhoz.html" else f"{k['title']} (Kollegalitás)"
                s["translations"].append({"source": lbl, "text": k["lyrics"]})
            else:
                src_label = f"{SRC_KOLL} – {k['title']}" if norm(k["title"]) != norm(s["title"]) and k["file"].lower() != "a_praeses_dala.html" else SRC_KOLL
                s["lyricsVersions"].append({"source": src_label, "text": k["lyrics"]})
        for g in k["sheets"]:
            ghash = hashlib.sha1(g.read_bytes()).hexdigest()
            if any(sh.get("_hash") == ghash for sh in s["sheets"]):
                continue
            name = f"koll_{g.stem}{g.suffix.lower()}"
            shutil.copy2(g, KOTTA_OUT / name)
            s["sheets"].append({"file": f"kotta/{name}", "source": SRC_KOLL, "_hash": ghash})

    for j in sorted(KOTTAK_JPG.glob("*.jpg")):
        jt = {"Bányász pohár": "Bányász pohárköszöntő"}.get(j.stem, j.stem)
        found = cat.find(j.stem)
        s = found[0] if found else cat.add({"title": jt, "section": "Nóták mappa"})
        name = f"notak_{slugify(j.stem)}.jpg"
        shutil.copy2(j, KOTTA_OUT / name)
        s["sheets"].insert(0, {"file": f"kotta/{name}", "source": "Nóták mappa (saját kotta)"})
        if j.stem == "Bányász pohár" and not s["lyricsVersions"]:
            mxml = SELMEC / "Nóták" / "Musicxml" / "Banyasz_poharkoszonto.musicxml"
            if mxml.exists():
                s["lyricsVersions"].append({
                    "source": "Nóták mappa (MusicXML)",
                    "text": extract_musicxml_lyrics(mxml),
                })

    # felvételek
    recs = json.loads((WORK / "recordings.json").read_text(encoding="utf-8"))
    unmatched = []
    for r in recs:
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

    # valódi duplikátumok kiszűrése (azonos forrásfájl / csak ID3 tag-ben eltérő másolat)
    def rec_priority(r):
        # előnyben a konkrétabb album/előadó (pl. Dudujka > Letöltések, Bursch > Selmeci dalok)
        bad = 1 if r["album"] in ("Letöltések", "Selmeci dalok") else 0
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
            uniq.append(r)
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
        if s["translations"]:
            search += " " + norm(" ".join(tr["text"] for tr in s["translations"]))
        out.append({
            "id": sid,
            "title": s["title"],
            "altTitles": s["altTitles"],
            "section": s["section"] or "Egyéb",
            "firstLine": first,
            "notes": s["notes"],
            "lyrics": s["lyricsVersions"],
            "translations": s["translations"],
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
