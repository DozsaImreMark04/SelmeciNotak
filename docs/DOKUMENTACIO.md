# Selmeci Nóták – Részletes Dokumentáció

Ez a dokumentum a **Selmeci Nóták** (`hu.selmec.notak`) Android alkalmazás teljes felépítését, adatfeldolgozási folyamatát, architektúráját, használatát és karbantartását mutatja be.

---

## 1. Projekt áttekintése

A projekt célja egy olyan **teljesen offline**, hordozható Android daloskönyv és zenelejátszó létrehozása, amely a selmeci diákhagyományok nótáinak:
- dalszövegeit, történeti megjegyzéseit és szómagyarázatait,
- kottáit (WebP),
- és több különböző előadói hangfelvételét

egységes, gyorsan kereshető, nótázás közben is kényelmesen olvasható felületen jeleníti meg.

### Összesített adatstatisztika
| Mutató | Érték |
| --- | --- |
| Összes nóta a katalógusban | **259** |
| Dalszöveggel rendelkező nóták | **242** (több nótánál 2–6 szövegváltozat) |
| Kottával rendelkező nóták | **106** (összesen 113 kottakép) |
| Hangfelvétellel rendelkező nóták | **205** (minden kottás nótához van hang!) |
| Egyedi hangfelvételek száma | **465** (~11,7 óra, 24 kbps VBR mono Opus) |
| Beágyazott assets összmérete | ~117,7 MB (hang: 113,8 MB, WebP kották: 3,2 MB, JSON: 0,7 MB) |
| Release APK mérete (R8 minifikált) | **~120 MB** (`minSdk 26`, Android 8.0+) |

---

## 2. Felhasznált források

Az adatbázis (`app/src/main/assets/catalog.json`) az alábbi forrásgyűjtemények automatizált feldolgozásával és párosításával készült:

### Dalszövegek és kották
1. **Nóták 2023 daloskönyv** – 231 nóta teljes dalszövege, fejezetbeosztása (*Himnuszok*, *Szakestélyek dalai*, *Szaknóták*, *További Bursch-nóták*, *Egyéb nóták*), szerzőségi/történeti megjegyzései és szómagyarázatai.
2. **Kollegalitás Asztaltársaság (Dunaújváros) – Kottás Daljegyzet** – 114 daljegyzet és 110 kotta.
3. **Kottagyűjtemény** – további nyomtatott kották (*A korhely halála*, *Bányász pohárköszöntő*, *Ragadd fülön barátom…*) és MusicXML dalszöveg (*Bányász pohárköszöntő*).

### Hangfelvétel-gyűjtemények
- **Dudujka-völgyi Rókák** – 133 felvétel
- **GEO Székesfehérvár** – *30 éves jubileumi* és *Csak csengj kupa (2003)* albumok
- **Soproni nóták** – 39 felvétel
- **Salgótarjáni Bányász-Kohász Dalkör** – 39 felvétel
- **Dunaújváros (Dunaújvárosi verzió)** – 34 dunaújvárosi felvétel
- **Közösségi gyűjtemény / Egyéni felvételek** – 31 felvétel (köztük Pető Márk felvétele)
- **Tatabányai Bányász Hagyományt Őrzők Férfikara – A mi dalaink** – 24 felvétel
- **Bacsó Adrián – Diákdalok** – 23 felvétel
- **Szakestély tartatik** – 23 felvétel
- **Bursch nóták / Selmeci dalok** – 32 felvétel
- **Zongora** – 8 kottából készült zongoradallam
- **Online gyűjtések és eredeti dallamforrások** – 12 felvétel (MIJOG, Miskolczi Pincék Asztaltársasága, Leel-Őssy Dániel, Rozmaringos Bányász Egylet, Alföldi Olajbányász Fúvószenekar, valamint 5 német/svéd eredeti dallamfelvétel)

---

## 3. Projektstruktúra

```text
SelmeciNotak/
├── README.md                              # Projekt bemutató
├── docs/
│   ├── DOKUMENTACIO.md                    # Ez a részletes dokumentáció
│   └── images/                            # Képernyőképek
├── gradle/
│   ├── libs.versions.toml                 # Függőségek verziói és az alkalmazás verziószáma
│   └── wrapper/                           # Gradle 9.9.4 wrapper
├── build.gradle.kts                       # Gyökér Gradle konfiguráció
├── settings.gradle.kts                    # Modulbeállítások
├── gradle.properties                      # JVM és AGP opciók
├── tools/
│   ├── prepare_audio.py                   # Hangfájlok gyűjtése és Opus konverzió
│   ├── build_catalog.py                   # Daloskönyv/kotta feldolgozás és párosítás
│   ├── import_dunaujvaros_yt.py           # Dunaújvárosi YouTube-felvételek importja
│   ├── import_online_songs.py             # Online forrású nóták és dallamok importja
│   ├── extra_songs.json                   # Kiegészítő nótaszövegek
│   ├── audio_lyrics.json                  # Hangfelvételek alapján kinyert szövegváltozatok
│   ├── extra_lyrics.json                  # Közösségi kiegészítő szövegváltozatok
│   ├── generate_kotta_musicxml.py         # MusicXML partitúrák előállítása
│   ├── render_kotta_melodies.py           # MuseScore 4 dallam-renderelés
│   └── musicxml/*.musicxml                # 8 kottás nóta MusicXML partitúrája
├── .github/workflows/release.yml          # Az APK és az asztali csomagok elkészítése kiadáskor
├── app/                                   # Android alkalmazás
│   ├── build.gradle.kts                   # Alkalmazás-modul (Media3, noCompress ogg)
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/                        # Az asztali változat is ezeket a fájlokat csomagolja be
│       │   ├── catalog.json               # Összeállított nótakatalógus
│       │   ├── audio/*.ogg                # 465 db mono Opus hangfelvétel
│       │   └── kotta/*.webp               # 113 db WebP kottakép
│       ├── res/                           # Adaptív ikon, témák, erőforrások
│       └── java/hu/selmec/notak/
│           ├── MainActivity.kt            # Belépési pont, KeepScreenOn, értesítési engedély
│           ├── AndroidPlatform.kt         # Az AppPlatform Androidon (assetek, SharedPreferences, APK telepítés)
│           └── player/
│               ├── PlaybackService.kt     # Media3 MediaSessionService (háttérlejátszás, notification widget)
│               └── Media3PlayerController.kt # MediaController kliens, sor (queue), loop és keverés
├── shared/                                # Közös kód (Compose Multiplatform)
│   └── src/commonMain/kotlin/hu/selmec/notak/
│       ├── platform/AppPlatform.kt        # Amit a két rendszer eltérően old meg
│       ├── data/
│       │   ├── SongModels.kt              # Katalógus adatmodellek, keresés-normalizálás
│       │   ├── PlaylistModels.kt          # Lejátszási lista adatmodellek (JSON szerializáció)
│       │   ├── CatalogRepository.kt       # JSON betöltés + beállítások (listák, kedvencek, loop)
│       │   └── AppUpdater.kt              # GitHub Release frissítés-ellenőrző és letöltő
│       ├── player/
│       │   ├── AudioPlayerController.kt   # A lejátszó közös felülete (interface)
│       │   └── PlaybackState.kt           # Lejátszási állapot, ismétlési módok
│       └── ui/
│           ├── SelmeciNotakApp.kt         # NavHost, széles ablakban kétpaneles elrendezés
│           ├── MainViewModel.kt           # Szűrés, rendezés, kedvencek, listák, frissítés, beállítások
│           ├── theme/Theme.kt             # Daloskönyv (világos) & Bányalámpa (sötét) téma
│           ├── components/
│           │   ├── PlayerComponents.kt    # MiniPlayerBar, SongPlayerDock, kottanézegető
│           │   ├── DesktopPlayerBar.kt    # Az asztali ablak lejátszó sávja, hangerővel
│           │   ├── PlaylistComponents.kt  # Listához adás, sor (QueueBottomSheet), dialógusok
│           │   ├── PointerModifiers.kt    # Egérgörgő-kezelés
│           │   └── UpdateComponents.kt    # Felugró frissítési ablak (letöltés és telepítés)
│           └── screens/
│               ├── SongListScreen.kt      # Daloskönyv és Listák fülek, kereső, szűrők
│               ├── PlaylistDetailScreen.kt # Lejátszási lista szerkesztése, átrendezése és indítása
│               └── SongDetailScreen.kt    # Szöveg, Kotta és Verziók fülek
└── desktop/                               # Windows és Linux alkalmazás
    ├── build.gradle.kts                   # Csomagolás (jpackage), assetek átvétele az app modulból
    ├── packaging/build-appimage.sh        # AppImage készítése
    └── src/main/kotlin/hu/selmec/notak/desktop/
        ├── Main.kt                        # Ablak és billentyűparancsok
        ├── DesktopPlatform.kt             # Az AppPlatform asztali gépen
        ├── DesktopInstaller.kt            # Az alkalmazás lecserélése az új kiadásra
        ├── JsonPreferenceStore.kt         # Beállítások JSON fájlban
        └── audio/                         # Ogg Opus dekódolás, lejátszás, sor, hangerő
```

---

## 4. Alkalmazás-architektúra

Az alkalmazás **Compose + MVVM** felépítést követ. A felület, az állapotkezelés és az adatréteg a `shared` modulban van, ezt használja az egy-Activity-s Android alkalmazás (`app`) és az asztali alkalmazás (`desktop`) is:

1. **Adatréteg (`data/`)**:
   - `CatalogRepository` a `Dispatchers.IO` szálon olvassa be és deszerializálja a `catalog.json` fájlt `kotlinx.serialization` segítségével.
   - A felhasználói beállítások (kedvencek listája, saját lejátszási listák JSON-ként, ismétlési és keverési mód, világos/sötét téma, dalszöveg betűmérete, képernyő ébren tartása) Androidon `SharedPreferences`-ben (`selmeci_notak_prefs`), asztali gépen egy `settings.json` fájlban tárolódnak (Windowson `%APPDATA%\SelmeciNotak`, Linuxon `~/.config/selmeci-notak`).
   - A `SongModels.kt` tartalmazza a `normalizeForSearch()` függvényt, amely ékezet- és írásjelmentes keresést biztosít a magyar ékezetes szövegekre.

2. **Állapotkezelés (`ui/MainViewModel.kt`)**:
   - Egyetlen `ViewModel` tartja kézben a betöltött dalokat, szűrőállapotokat (`FilterState`), rendezési módot (`SortMode`), kedvenceket és témabeállításokat.
   - A szűrt dalok listája reaktívan, `combine(...)` + `stateIn(...)` (`StateFlow<SongListUiState>`) segítségével frissül.

3. **Hanglejátszás és háttérszolgáltatás Androidon (`player/PlaybackService.kt`, `player/Media3PlayerController.kt`)**:
   - **AndroidX Media3 ExoPlayer + MediaSessionService** (`1.11.2`) végzi az `asset:///audio/<id>.ogg` fájlok dekódolását, lejátszását, a lejátszási sor (`queue`), az ismétlés (`REPEAT_MODE_OFF` / `REPEAT_MODE_ALL` / `REPEAT_MODE_ONE`) és a keverés (`shuffleModeEnabled`) kezelését háttérben futó `mediaPlayback` foreground szolgáltatásként.
   - A `MediaSession` automatikusan biztosítja az Android értesítési és zárképernyős lejátszó widgetet (ikonnal, metaadatokkal, tekerősávval, Előző / Lejátszás–Szünet / Következő, valamint egyéni Ismétlés és Keverés gombokkal). Az értesítésre koppintva az alkalmazás közvetlenül az épp szóló nótára ugrik.
   - A `Media3PlayerController` `MediaController`-en keresztül csatlakozik a `PlaybackService`-hez, és `StateFlow<PlaybackUiState>` segítségével frissíti a `SongPlayerDock`, a `MiniPlayerBar` és a `QueueBottomSheet` felületet.
   - Az APK csomagolásnál az `app/build.gradle.kts`-ben be van állítva az `androidResources { noCompress += listOf("ogg", "webp") }`, így az Opus fájlok tömörítetlenül (`STORE`) kerülnek az APK-ba, ami gyorsabb indítást és pontosabb tekerést (seek) tesz lehetővé felesleges ZIP-kibontási terhelés nélkül.
   - A puffer-kiürülés és recsegés elkerülésére a `DefaultRenderersFactory` egyedi `DefaultAudioSink`-ot és megnövelt `DefaultAudioTrackBufferSizeProvider`-t használ (**1,5–3 másodperces PCM puffer**, `pcmBufferMultiplicationFactor = 8`), valamint `DefaultLoadControl`-t (15–30 mp előtöltéssel) és automatikus audio focus kezelést (`USAGE_MEDIA`, `CONTENT_TYPE_MUSIC`, `handleAudioBecomingNoisy = true`).

4. **Felület és navigáció (`ui/SelmeciNotakApp.kt`, `ui/screens/`, `ui/components/`)**:
   - Három fő útvonal (`NavHost`): `"list"` (`SongListScreen` – *Daloskönyv* és *Listák* fülekkel), `"playlist/{playlistId}"` (`PlaylistDetailScreen`) és `"detail/{songId}"` (`SongDetailScreen`).
   - A `SongDetailScreen` csak az adott nótához ténylegesen elérhető füleket jeleníti meg (`Szöveg`, `Kotta`, `Verziók`). Ha egy nótához több szövegváltozat vagy forrás tartozik (pl. *Dal az Elnökhöz* 1–3. változata, *Nóták 2023* és *Kollegalitás* változatok), a `Szöveg` fül tetején a **Szövegváltozatok** választóval közvetlenül váltható az összes verzió.
   - A kottaképek (`GIF`/`JPG`) aszinkron módon (`Dispatchers.IO`) töltődnek be, és egy dedikált teljes képernyős dialógusban (`FullscreenSheetDialog`) 100%–450% között szabadon nagyíthatók és mozgathatók.
   - A `KeepScreenOnEffect` a részletoldalon aktívan tartja a kijelzőt (`FLAG_KEEP_SCREEN_ON`), amíg a felhasználó ki nem kapcsolja a felső sávban.

5. **Beépített alkalmazás-frissítés (`data/AppUpdater.kt`, `ui/components/UpdateComponents.kt`)**:
   - Internetkapcsolat esetén induláskor csendben lekérdezi a GitHub `releases/latest` végpontot; ha nincs újabb verzió vagy offline a készülék, semmilyen felületi elem vagy hibaüzenet nem jelenik meg.
   - Újabb verzió esetén automatikusan megjelenik egy kis felugró frissítési ablak a változáslistával (a *Később* gomb 12 órára elhalasztja az adott verzió jelzését), amelyből egy koppintással letölthető az `.apk` az alkalmazás gyorsítótárába (`cacheDir/updates/`, valós idejű haladásjelzéssel), majd `FileProvider` segítségével elindítja a rendszer APK-telepítőjét. Ha az *„Ismeretlen alkalmazások telepítése”* még nincs engedélyezve, közvetlenül a beállításokra navigál, visszatéréskor (`ON_RESUME`) pedig automatikusan elindítja a telepítést. A régi gyorsítótárazott APK-k induláskor automatikusan törlődnek.

6. **Asztali változat (`desktop/`)**:
   - A Media3 csak Androidon érhető el, ezért az asztali lejátszó saját: az `OggOpusFile` bontja fel az Ogg fájlt, a Concentus dekódolja az Opus csomagokat, a hangot pedig a `javax.sound` játssza le. A sor, az ismétlés és a keverés ugyanúgy működik, mint Androidon.
   - Legalább 900 dp széles ablakban a lista és a megnyitott nóta egymás mellett látszik. Ha a nóta panelje eléri a 760 dp-t, a szöveg és a kotta is egymás mellé kerül.
   - Frissítéskor Linuxon az alkalmazás lecseréli a saját AppImage fájlját, és újraindul. Windowson elindítja a letöltött telepítőt, és kilép, mert futás közben a telepítő nem tudná felülírni a fájljait.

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
          "file": "kotta/koll_banyasz_himnusz.webp",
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

A `tools/` mappában található Python szkriptekkel bármikor frissíthető a daloskönyv egy tetszőleges forrásmappából (`--sources <forrásmappa>` vagy `SELMEC_SOURCES_DIR` környezeti változóval):

### Szükséges Python csomagok
```bash
pip install pymupdf pillow imageio-ffmpeg
```

### Futtatás új fájlok hozzáadása után
1. Helyezd el az új `.mp3`, `.m4a`, `.ogg`, `.wma` vagy `.wav` fájlokat a forrásgyűjtemény megfelelő mappájába.
2. Futtasd sorban a két szkriptet a projekt gyökeréből:
   ```powershell
   python tools/prepare_audio.py --sources <forrásmappa>
   python tools/build_catalog.py --sources <forrásmappa>
   ```
   - `prepare_audio.py`: összegyűjti a hangfájlokat, 2-menetes EBU R128 hangerő-normalizálással (`-12 LUFS`, `-1.0 dBTP` True Peak limittel) konvertálja őket 24 kbps VBR mono Opus-ra (40 ms keret, `app/src/main/assets/audio/<hash>.ogg`); `--force` kapcsolóval minden fájl újrakonvertálható.
   - `build_catalog.py`: feldolgozza a daloskönyv és daljegyzet forrásokat, egységesíti a refrén- és szólamjelöléseket, WebP-re konvertálja a kottákat (GIF → veszteségmentes WebP, JPG → `q=70` WebP), pontos és fuzzy egyezéssel (+ alias-táblával) párosítja a hangfelvételeket, kiszűri a duplikátumokat, törli a fel nem használt `.ogg` fájlokat, és kiírja az új `catalog.json`-t + `tools/_work/match_report.txt` ellenőrző riportot.
3. Fordítsd újra az alkalmazást Android Studióban vagy parancssorból (`.\gradlew.bat assembleRelease`).

---

## 7. Build és emulátor megjegyzések

- **Verziószám és kiadás:** a verziót a `gradle/libs.versions.toml` tárolja (`appVersionName`, `appVersionCode`), így a két alkalmazás mindig azonos verziójú. A GitHub kiadás címkéje `v<appVersionName>` legyen (pl. `v1.8.0`), különben a build hibával leáll. A kiadást a megszokott módon, saját leírással kell közzétenni a GitHubon, fájlok nélkül. Ezután a `release.yml` workflow elkészíti és a kiadáshoz csatolja az APK-t, a Windows telepítőt és az AppImage fájlt, a leíráshoz pedig nem nyúl. Amíg egy fájl nincs fent, a frissítés-ellenőrző sem ajánlja fel az új verziót.
- **Aláírókulcs a GitHubon (egyszeri beállítás):** az eddigi APK-kat a fejlesztői gép debug kulcsa írta alá. Az Android csak ugyanazzal a kulccsal aláírt frissítést fogad el, ezért a workflow-nak is erre van szüksége. Az alábbi parancs a vágólapra másolja a kulcsot, amelyet `DEBUG_KEYSTORE_BASE64` néven kell felvenni a repó **Settings → Secrets and variables → Actions** oldalán:
  ```powershell
  [Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\.android\debug.keystore")) | Set-Clipboard
  ```
  Ha a kulcs hiányzik vagy nem egyezik az eddigivel, a workflow nem tölt fel APK-t. A `debug.keystore` fájlról érdemes biztonsági mentést is tartani, mert nélküle a felhasználók csak újratelepítéssel tudnának frissíteni, ami törli a kedvenceiket és a listáikat.
- **Ékezetes mappaút Windows alatt:** Ha a projekt elérési útja ékezetes karaktert tartalmaz, az AGP 9 alapértelmezett útvonal-ellenőrzését a `gradle.properties`-ben szereplő `android.overridePathCheck=true` kapcsolja ki.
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

- **`v1.9.5` (`versionCode 14`)**
  - **3 teljesen új nóta szöveggel, történeti háttérrel és hangfelvétellel:** *Földmérők vagyunk mi…* (1994-es GEO-változat, Leel-Őssy Dániel), *Nem ütik a jogászt agyon* (régi eperjes–miskolci jogászcsárdás 2 szövegváltozattal és 2 felvétellel: MIJOG *„Vasból-vagyon” jogász-férfikar* + hagyományos előadás), valamint *Az avasi bujdosó pohár dala* (Miskolczi Pincék Asztaltársasága).
  - **Hangfelvételek 7 korábban hang nélküli nótához:** magyar felvételek a *Szervusz, te bányász testvér* (Rozmaringos Bányász Egylet) és az *Olajbányász induló* (Tiszaföldvári Kórus & Alföldi Olajbányász Fúvószenekar) nótákhoz, valamint eredeti német és svéd dallamforrások a *Zöldüljön a fenyőnk* (*Es grüne die Tanne*), *Az orvos tanácsa* (*Einst hat mir mein Leibarzt geboten*, 2 felvétel), *Mit keres a vadász…* (*Der Jäger*, Schubert / Fritz Wunderlich), *Téged, óh te szép erdő…* (*Wer hat dich, du schöner Wald*, Mendelssohn / Der Montanara Chor) és *Most Ádámra egy kupát!* (*Adams skål, vår gamla far!*, C. M. Bellman / Lena Lövdahl & Gertrud Stenung) nótákhoz.
  - **Egységes hangnormalizálás és import szkript:** mind a 12 új felvétel 2-menetes `-12 LUFS` EBU R128 normalizálással, 24 kbps mono Opus formátumban került beépítésre (`tools/import_online_songs.py`) (**259 nóta, 242 dalszöveg, 205 hangos nóta, 465 felvétel**).
- **`v1.9.3` (`versionCode 13`)**
  - **Professzor nóta besorolása a *Juppajdé* alá:** a két korábbi különálló felvétel (*Nóta, oktatóra – GEO Székesfehérvár*, *Professzor nóta – Tatabánya*) a *Juppajdé* alá került (`Professzor nóta`, `Profnóta`, `Nóta, oktatóra` alternatív címekkel).
  - **20 hangfelvétel alapján kinyert szövegváltozat (18 dalhoz):** a *Juppajdé* 3 profnóta/GEO változata, a 6 korábban szöveg nélküli énekes/prózai felvétel (*Bucsi Vera*, *Lám ma is vigad*, *Nincsenek már selmeci diákok*, *Ősi székely himnusz*, *Székely himnusz*, *Vadász himnusz*), valamint 11 meglévő dal lényegesen eltérő vagy plusz versszakos felvétele (*A mi várunk*, *Akárhogy bámulok*, *Az erdésznek jól megy dolga*, *Boldogtalan az az anya*, *Didergés*, *Flandorffer utca*, *Hol van a jókedv…?*, *Le fenékig!*, *Lehullott a bükkfa erdő…*, *Sza-sza-szakestély*, *Tíz kicsi erdőmester*).
  - **Közösségi szövegváltozatok hozzáadása:** *A pápa és a szultán* (Soproni plusz 3 versszak), *Bányász, bányász* (Gépészmérnök átirat), *Flandorffer utca* (alternatív 2. versszak és a 3. versszak 11 idegen nyelven).
  - **Felvétel-besorolás javítása:** a soproni *A Praeses Dala* felvétel átsorolva a *Dal az Elnökhöz* alá (**256 nóta, 239 dalszöveg, 195 hangos nóta, 453 felvétel**).
- **`v1.9.0` (`versionCode 12`)**
  - **Asztali változat Windowsra és Linuxra:** ugyanaz a daloskönyv telepítőként (`.exe`) és AppImage fájlként, kétpaneles elrendezéssel, hangerő-szabályzóval, billentyűparancsokkal és beépített frissítéssel.
  - **Közös kód:** a felület és az adatréteg a `shared` modulba került, amelyet az Android- és az asztali alkalmazás is használ.
  - **Kiadás GitHub Actions segítségével:** a kiadás közzététele után az APK és az asztali csomagok maguktól készülnek el, és a kiadáshoz csatolódnak.
  - **Javítás:** a lejátszási sor nézetben keskeny kijelzőn már nem törik több sorba a *Leállítás* gomb felirata.
- **`v1.8.0` (`versionCode 11`)**
  - **Balra-jobbra lapozás (`HorizontalPager`):** ujjhúzással is váltható a főképernyőn a *Daloskönyv ↔ Listák* nézet, valamint a nótákon belül a *Szöveg ↔ Kotta ↔ Verziók* fülek.
  - **Villanásmentes képernyőváltás:** a `NavHost` mögötti háttér és az ablak színe (`window_background`) is a világos/sötét témához igazodik, megszüntetve a nóták megnyitásakor jelentkező fehér villanást.
  - **Letisztult szűrősáv:** a *Hanggal*, *Kottával* és *2+ verzió* szűrősorból eltávolítva a találatszámláló és a *Mind* gomb.
- **`v1.7.5` (`versionCode 10`)**
  - **Lejátszási listák (Playlistek) és lejátszási sor (Queue):** új *Listák* fül a főképernyőn saját listák létrehozásával, átnevezésével, törlésével, átrendezésével és nótánként választható felvétel-verzióval; gyors *Kedvencek* / *Összes hangos* lejátszás, *Következőnek* / *Sor végére* műveletek, keverés (*Shuffle*) és interaktív sor (`QueueBottomSheet`) listaként történő mentéssel.
  - **Értesítési és zárképernyős lejátszó widget:** Media3 `MediaSessionService` alapú háttérlejátszás `mediaPlayback` foreground szolgáltatással, natív értesítési és zárképernyős lejátszóval (alkalmazásikon, előadó/cím, tekerősáv, Előző / Lejátszás–Szünet / Következő, Ismétlés és Keverés gombok), valamint Android 13+ értesítési engedélykéréssel az első lejátszáskor.
  - **Loopolás (Ismétlés):** egyetlen dal (`1 dal ismétlése`) és teljes lejátszási lista (`Lista ismétlése` / `1 dal ismétlése`) ismétlése a lejátszóból, a lejátszási sorból és közvetlenül az értesítési widgetből is, megjegyzett állapottal.
- **`v1.7.1` (`versionCode 9`)**
  - **Fejléc javítása és letisztult frissítési felület:** eltávolítva a felső sávból a manuális frissítés gomb (amely összenyomta a fejlécet) és a lista feletti értesítő sáv. Mostantól ha nincs új verzió, semmi nem jelenik meg; új kiadás esetén automatikusan egy kis felugró ablak jelzi a frissítést (a *Később* gomb 12 órára elhalasztja).
- **`v1.7.0` (`versionCode 8`)**
  - **Beépített GitHub frissítés-ellenőrző és alkalmazáson belüli APK-telepítő:** internetkapcsolat esetén automatikusan (6 óránként) és a felső sáv gombjával manuálisan is ellenőrzi a legújabb GitHub Release-t, új verzió esetén sávval és részletes ablakkal jelez, valós idejű haladásjelzéssel letölti az `.apk`-t az alkalmazás gyorsítótárába, majd `FileProvider`-rel közvetlenül elindítja a rendszertelepítőt (hiányzó engedélynél a beállításokra navigál, visszatéréskor automatikusan folytatja). Offline módban továbbra is teljesen észrevétlen és 100%-ban internet nélkül használható.
- **`v1.6.0` (`versionCode 7`)**
  - **34 dunaújvárosi nótafelvétel hozzáadása** (`Dunaújváros` / `Dunaújvárosi verzió`, 2-menetes `-12 LUFS` EBU R128 normalizálással és 24 kbps mono Opus tömörítéssel), köztük két új tétel teljes szöveggel (*Bölcsész Himnusz (dunaújvárosi)*, *Tavaszi szél*) és első valódi hangfelvétel a *Gépész Himnusz (dunaújvárosi)*, *Szervező Himnusz*, *Műszaki Menedzser Himnusz* és *A mi várunk* nótákhoz (**257 nóta, 196 hangos nóta, 453 felvétel**).
  - **Egységes refrén- és szólam-kiemelés:** mind a 239 `Ref.:` / `Ref.` / `Ref. ://` jelölés és minden szereplő/szólam egységesen normalizálva és kiemelve az alkalmazásban.
  - **Szöveg- és kiegészítés-javítások:** fejezetbevezető prózák eltávolítása a fejezethatáros dalokból (*Főhajtás a túlvilágra*, *Egészségügyis Himnusz*, *Geodéta induló*, *Menzanóta*), *balekkeresztelő* párbeszéd visszarakása a dalszövegbe, *Firmaköszöntő* és *Firma köszöntő* szétválasztása, 25 összeolvadt lábjegyzetes szó javítása, 143 lábjegyzet olvasható **Szómagyarázat:** blokká alakítása, valamint a Kollegalitás HTML-ek szólamigazításának és sortöréseinek javítása.
  - **Letisztult metaadatok:** lokális mappanevek és gép-útvonalak eltávolítása az alkalmazásból, a szkriptekből és a dokumentációból; a 8 kottából generált dallam egyszerű **Zongora** megjelölése.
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
