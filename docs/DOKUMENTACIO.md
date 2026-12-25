# Selmeci Nóták – Részletes Dokumentáció

Ez a dokumentum a **Selmeci Nóták** (`hu.selmec.notak`) Android alkalmazás teljes felépítését, adatfeldolgozási folyamatát, architektúráját, használatát és karbantartását mutatja be.

---

## 1. Projekt áttekintése

A projekt célja egy olyan **teljesen offline**, hordozható Android daloskönyv és zenelejátszó létrehozása, amely a helyi gyűjteményben található selmeci diáknóták:
- dalszövegeit és történeti megjegyzéseit,
- kottáit (GIF / JPG),
- és több különböző előadói hangfelvételét

egységes, gyorsan kereshető, nótázás közben is kényelmesen olvasható felületen jeleníti meg.

### Összesített adatstatisztika
| Mutató | Érték |
| --- | --- |
| Összes nóta a katalógusban | **254** |
| Dalszöveggel rendelkező nóták | **230** (több nótánál 2–3 szövegforrás) |
| Kottával rendelkező nóták | **106** (összesen 113 kottakép) |
| Hangfelvétellel rendelkező nóták | **192** (minden kottás nótához van hang!) |
| Egyedi hangfelvételek száma | **419** (~10,3 óra, 24 kbps VBR mono Opus, benne 8 MuseScore 4 kottadallam) |
| Beágyazott assets összmérete | ~103,8 MB (hang: 100,0 MB, WebP kották: 3,2 MB, JSON: 0,6 MB) |
| Release APK mérete (R8 minifikált) | **~105,4 MB** (`minSdk 26`, Android 8.0+) |

---

## 2. Felhasznált források

Az adatbázis (`app/src/main/assets/catalog.json`) az alábbi helyi források automatizált feldolgozásával és párosításával készült:

### Dalszövegek és kották
1. **`Nóták 2023.pdf`** – 231 nóta teljes dalszövege, fejezetbeosztása (*Himnuszok*, *Szakestélyek dalai*, *Szaknóták*, *További Bursch-nóták*, *Egyéb nóták*) és szerzőségi/történeti megjegyzései.
2. **Kollegalitás Asztaltársaság (Dunaújváros) – Kottás Daljegyzet** – 114 HTML daljegyzet és 111 GIF kotta.
3. **`Selmec/Nóták/Kották` és `Musicxml`** – további JPG kották (*Bányász pohár*, *Jöjj pajtás*, *Korhely*) és MusicXML dalszöveg (*Bányász pohárköszöntő*).

### Hangfelvétel-gyűjtemények
- **Dudujka-völgyi Rókák** (`notázás/Dudujka_volgyi_Rokak_notak/wma`) – 133 WMA felvétel
- **Plusz nóták / Egyéni felvételek** (`notázás/plusz noták`) – 30 MP3 / OGG / M4A felvétel (köztük Pető Márk felvétele)
- **GEO Székesfehérvár** – *30 éves jubileumi* és *Csak csengj kupa (2003)* albumok
- **Soproni nóták** (`Soproni.zip`)
- **Bacsó Adrián – Diákdalok** (`BACSÓ ADRIÁN - Diákdalok.zip`)
- **Salgótarjáni Bányász-Kohász Dalkör** (`Bányász-Kohász Dalkör Salgótarján.zip`)
- **Tatabányai Bányász Hagyományt Őrzők Férfikara – A mi dalaink**
- **Selmeci dalok / Bursch nóták / Himnuszok** (`Selmeci dalok.zip`)
- **Szakestély tartatik** (`Szakestély tartatik.zip`)
- **Saját felvételek** (`Selmec/Nóták/A Korsómester dala.m4a`)

---

## 3. Projektstruktúra

```text
SelmeciNotak/
├── README.md                              # Projekt bemutató
├── docs/
│   ├── DOKUMENTACIO.md                    # Ez a részletes dokumentáció
│   └── images/                            # Képernyőképek
├── gradle/
│   ├── libs.versions.toml                 # Függőségek verziókatalógusa
│   └── wrapper/                           # Gradle 9.9.4 wrapper
├── build.gradle.kts                       # Gyökér Gradle konfiguráció
├── settings.gradle.kts                    # Modulbeállítások
├── gradle.properties                      # JVM és AGP opciók
├── tools/
│   ├── prepare_audio.py                   # Hangfájlok gyűjtése és Opus konverzió
│   └── build_catalog.py                   # PDF/HTML/kotta feldolgozás és párosítás
└── app/
    ├── build.gradle.kts                   # Alkalmazás-modul (Compose, Media3, noCompress ogg)
    └── src/main/
        ├── AndroidManifest.xml
        ├── assets/
        │   ├── catalog.json               # Összeállított nótakatalógus
        │   ├── audio/*.ogg                # 411 db mono Opus hangfelvétel
        │   └── kotta/*.webp               # 113 db WebP kottakép
        ├── res/                           # Adaptív ikon, témák, erőforrások
        └── java/hu/selmec/notak/
            ├── MainActivity.kt            # Belépési pont, NavHost, KeepScreenOn, SystemBars
            ├── data/
            │   ├── SongModels.kt          # Katalógus adatmodellek, keresés-normalizálás
            │   └── CatalogRepository.kt   # JSON betöltés + SharedPreferences mentés
            ├── player/
            │   └── AudioPlayerController.kt # Media3 ExoPlayer vezérlés + StateFlow
            └── ui/
                ├── MainViewModel.kt       # Szűrés, rendezés, kedvencek, beállítások
                ├── theme/Theme.kt         # Daloskönyv (világos) & Bányalámpa (sötét) téma
                ├── components/
                │   └── PlayerComponents.kt # MiniPlayerBar, SongPlayerDock, kottanézegető
                └── screens/
                    ├── SongListScreen.kt  # Főlista, kereső, kategória- és tartalomszűrők
                    └── SongDetailScreen.kt # Szöveg, Kotta és Verziók fülek
```

---

## 4. Alkalmazás-architektúra

Az alkalmazás **egy-Activity-s Jetpack Compose + MVVM** felépítést követ:

1. **Adatréteg (`data/`)**:
   - `CatalogRepository` a `Dispatchers.IO` szálon olvassa be és deszerializálja az `assets/catalog.json` fájlt `kotlinx.serialization` segítségével.
   - A felhasználói beállítások (kedvencek listája, világos/sötét téma, dalszöveg betűmérete, képernyő ébren tartása) `SharedPreferences`-ben (`selmeci_notak_prefs`) tárolódnak.
   - A `SongModels.kt` tartalmazza a `normalizeForSearch()` függvényt, amely ékezet- és írásjelmentes keresést biztosít a magyar ékezetes szövegekre.

2. **Állapotkezelés (`ui/MainViewModel.kt`)**:
   - Egyetlen `AndroidViewModel` tartja kézben a betöltött dalokat, szűrőállapotokat (`FilterState`), rendezési módot (`SortMode`), kedvenceket és témabeállításokat.
   - A szűrt dalok listája reaktívan, `combine(...)` + `stateIn(...)` (`StateFlow<SongListUiState>`) segítségével frissül.

3. **Hanglejátszás (`player/AudioPlayerController.kt`)**:
   - **AndroidX Media3 ExoPlayer** (`1.11.2`) végzi az `asset:///audio/<id>.ogg` fájlok dekódolását és lejátszását.
   - Az APK csomagolásnál az `app/build.gradle.kts`-ben be van állítva az `androidResources { noCompress += listOf("ogg") }`, így az Opus fájlok tömörítetlenül (`STORE`) kerülnek az APK-ba, ami gyorsabb indítást és pontosabb tekerést (seek) tesz lehetővé felesleges ZIP-kibontási terhelés nélkül.
   - A puffer-kiürülés és recsegés elkerülésére a `DefaultRenderersFactory` egyedi `DefaultAudioSink`-ot és megnövelt `DefaultAudioTrackBufferSizeProvider`-t használ (**1,5–3 másodperces PCM puffer**, `pcmBufferMultiplicationFactor = 8`), valamint `DefaultLoadControl`-t (15–30 mp előtöltéssel) és automatikus audio focus kezelést (`USAGE_MEDIA`, `CONTENT_TYPE_MUSIC`, `handleAudioBecomingNoisy = true`).
   - A lejátszási állapot (`PlaybackUiState`) `StateFlow`-n keresztül frissíti mind a részletoldali `SongPlayerDock`-ot, mind a főlista alján megjelenő `MiniPlayerBar`-t.

4. **Felület és navigáció (`MainActivity.kt`, `ui/screens/`, `ui/components/`)**:
   - Két fő útvonal (`NavHost`): `"list"` (`SongListScreen`) és `"detail/{songId}"` (`SongDetailScreen`).
   - A `SongDetailScreen` csak az adott nótához ténylegesen elérhető füleket jeleníti meg (`Szöveg`, `Kotta`, `Verziók`). Ha egy nótához több szövegváltozat vagy forrás tartozik (pl. *Dal az Elnökhöz* 1–3. változata, *Nóták 2023* és *Kollegalitás* változatok), a `Szöveg` fül tetején a **Szövegváltozatok** választóval közvetlenül váltható az összes verzió.
   - A kottaképek (`GIF`/`JPG`) aszinkron módon (`Dispatchers.IO`) töltődnek be `BitmapFactory`-val, és egy dedikált teljes képernyős dialógusban (`FullscreenSheetDialog`) 100%–450% között szabadon nagyíthatók és mozgathatók.
   - A `KeepScreenOnEffect` a részletoldalon aktívan tartja a kijelzőt (`FLAG_KEEP_SCREEN_ON`), amíg a felhasználó ki nem kapcsolja a felső sávban.

---

## 5. Katalógus JSON séma (`assets/catalog.json`)

```json
{
  "version": 1,
  "songs": [
    {
      "id": "banyasz-himnusz",
      "title": "Bányász Himnusz",
      "altTitles": [],
      "section": "Himnuszok",
      "firstLine": "Szerencse fel! Szerencse le!",
      "notes": "Megjegyzés: ...",
      "lyrics": [
        {
          "source": "Nóták 2023 daloskönyv",
          "text": "Szerencse fel! Szerencse le!\n..."
        }
      ],
      "sheets": [
        {
          "file": "kotta/koll_banyasz_himnusz.gif",
          "source": "Kollegalitás Asztaltársaság (Dunaújváros) daljegyzet"
        }
      ],
      "recordings": [
        {
          "file": "audio/f5a5ec67a516.ogg",
          "title": "Bányász himnusz (Szerencse fel...)",
          "album": "30 éves jubileumi",
          "artist": "GEO Székesfehérvár",
          "duration": 101.0
        }
      ],
      "search": "banyasz himnusz szerencse fel ..."
    }
  ]
}
```

---

## 6. Adatfeldolgozó pipeline és új nóták hozzáadása

A `tools/` mappában két Python szkript található, amelyekkel bármikor frissíthető a daloskönyv, ha új felvételek vagy kották kerülnek a `Selmec/notázás` mappába:

### Szükséges Python csomagok
```bash
pip install pymupdf pillow imageio-ffmpeg
```

### Futtatás új fájlok hozzáadása után
1. Másold az új `.mp3`, `.m4a`, `.ogg`, `.wma` vagy `.wav` fájlokat a `Selmec/notázás/` mappába vagy annak bármely almappájába (pl. `plusz noták`).
2. Futtasd sorban a két szkriptet a projekt gyökeréből:
   ```powershell
   python tools/prepare_audio.py
   python tools/build_catalog.py
   ```
   - `prepare_audio.py`: összegyűjti a hangfájlokat, 2-menetes EBU R128 hangerő-normalizálással (`-12 LUFS`, `-1.0 dBTP` True Peak limittel) konvertálja őket 24 kbps VBR mono Opus-ra (40 ms keret, `app/src/main/assets/audio/<hash>.ogg`); `--force` kapcsolóval minden fájl újrakonvertálható.
   - `build_catalog.py`: feldolgozza a `Nóták 2023.pdf` és Kollegalitás HTML/GIF forrásokat, WebP-re konvertálja a kottákat (GIF → veszteségmentes WebP, JPG → `q=70` WebP), pontos és fuzzy egyezéssel (+ alias-táblával) párosítja a hangfelvételeket, kiszűri a duplikátumokat, törli a fel nem használt `.ogg` fájlokat, és kiírja az új `catalog.json`-t + `tools/_work/match_report.txt` ellenőrző riportot.
3. Fordítsd újra az alkalmazást Android Studióban vagy parancssorból (`.\gradlew.bat assembleRelease`).

---

## 7. Build és emulátor megjegyzések

- **Ékezetes mappaút Windows alatt:** Ha a projekt elérési útja ékezetes karaktert tartalmaz (pl. `mappák`), az AGP 9 alapértelmezett útvonal-ellenőrzését a `gradle.properties`-ben szereplő `android.overridePathCheck=true` kapcsolja ki.
- **Emulátor hangminőség (Windows):** Android Emulátoron a QEMU virtuális mikrofonja (`hw.audioInput=yes`) és a QuickBoot snapshot visszatöltése esetenként hangkeverő-késést és recsegést okozhat (különösen USB/vezeték nélküli fejhallgatóknál). Az AVD `config.ini` fájljában javasolt beállítások:
  ```ini
  hw.audioInput=no
  hw.ramSize=4096
  fastboot.forceColdBoot=yes
  fastboot.forceFastBoot=no
  ```
  Valódi Android telefonon ez az emulátoros jelenség nem lép fel.

---

## 8. Verziótörténet

- **`v1.5.0` (`versionCode 6`)**
  - **MuseScore Studio 4-gyel generált zongoradallam mind a 8 korábban hang nélküli kottás nótához** (*Báli mulató*, *Bányász pohárköszöntő*, *Gépész Himnusz (dunaújvárosi)*, *Rotschild nóta*, *Szép a bányászélet*, *Szép városka Sopron*, *Szervező Himnusz*, *Üdv az erdésznek*): így már **mind a 106 kottás nóta meghallgatható** (192 hangos nóta, 419 felvétel, +0,95 MB összméret).
  - A MusicXML források (`tools/musicxml/*.musicxml`) és a renderelő szkriptek (`tools/generate_kotta_musicxml.py`, `tools/render_kotta_melodies.py`) bekerültek a repóba.
- **`v1.4.0` (`versionCode 5`)**
  - **60%-os APK méretcsökkentés (261,0 MB → 104,4 MB):**
    - Áttérés **R8-cal minifikált és erőforrás-zsugorított Release buildre** (`classes.dex`: 20,3 MB → **1,73 MB**).
    - Mind a 411 hangfelvétel átalakítása **24 kbps VBR mono Ogg Opus**-ra (40 ms keret, `-1,0 dB` csúcskorlátozóval, `-12 LUFS` hangerejének megtartásával: 235,1 MB → **99,0 MB**).
    - Mind a 113 kottakép konvertálása **WebP**-re (110 GIF → veszteségmentes WebP, 3 JPG → `q=70` WebP: 4,82 MB → **3,17 MB**).
- **`v1.3.0` (`versionCode 4`)**
  - A hibás **`Visszaitatás`** fül és adatmező eltávolítása; a nóta részletezőben újra letisztult `Szöveg` | `Kotta` | `Verziók` elrendezés jelenik meg.
  - Az összes alternatív szövegváltozat (pl. *Dal az Elnökhöz* 1–3. változat, *A vén kaszás*, *Adná az ég*, *Elázott holmit szállított…*, *Hű cimborák együtt ülünk…*, *Flandorffer utca*, *Koccints! Selmecünk…*) közvetlenül a **`Szöveg`** fülön, több sorba törő **Szövegváltozatok** választógombokkal olvasható és váltható.
- **`v1.2.0` (`versionCode 3`)**
  - Mind a 411 hangfelvétel **2-menetes EBU R128 hangerő-normalizálása** (`-12 LUFS`, `-1.0 dBTP` csúcskorlátozással) az eredeti forrásfájlokból: a korábban halk felvételek (+6…+17 dB-lel hangosabbak lettek) és a túlvezérelt felvételek is egységes, tiszta, torzításmentes hangerőn szólnak.
  - A külön fül átnevezése **`Visszaitatás`**-ra (korsó ikonnal).
- **`v1.1.0` (`versionCode 2`)**
  - Külön **`Fordítás`** fül a több fordítással rendelkező nótáknál (13 nóta, pl. *A vén kaszás*, *Adná az ég*, *Dal az Elnökhöz*, *Elázott holmit szállított…*, *Hű cimborák együtt ülünk…*, *Jó estét cimbora*, *Ragadd fülön barátom…*).
  - 13 azonos, korábban külön szedett nóta/fordítás egyesítése (pl. *Geológus nóta* ← *A miskolci egyetemen…*, *Lehullott a bükkfa erdő…* ← *Hont-, majd Sopron vármegye eladó leányainak dala*, *Kovács nóta* ← *Kohász nóta*, *A Garamon átvonul három diák* ← *A csárdásné lánya* stb.).
  - Hibás Kollegalitás-források javítása (*Adná az ég*, *Dal az Elnökhöz* / *Praeses dala*) és duplikált kottakép kiszűrése.
- **`v1.0.0` (`versionCode 1`)**
  - Első teljes offline kiadás (szövegek, nagyítható kották, 411 Opus hangfelvétel, többverziós Media3 ExoPlayer lejátszó, világos/sötét téma, keresés és kedvencek).
