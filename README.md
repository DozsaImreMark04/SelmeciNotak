# Selmeci Nóták – Offline Android Daloskönyv és Nótalejátszó

Modern, teljesen **offline** Android alkalmazás a selmeci diákhagyományok nótáinak böngészéséhez, dalszövegeinek és kottáinak olvasásához, valamint több előadói változat egyetlen koppintással történő meghallgatásához.

> **Tartalom:** **259 nóta** • **242 dalszöveg** (több forrásból és hangfelvételek alapján kinyert változatokkal + történeti háttérjegyzetekkel és szómagyarázatokkal) • **106 kotta** (WebP – **mind a 106 kottás nótához tartozik hangfelvétel vagy zongoradallam!**) • **205 hanggal rendelkező nóta**, összesen **465 egyedi mono Opus (`.ogg`) felvétellel** (~11,7 óra hanganyag).

---

## Képernyőképek

| Daloskönyv (világos mód) | Dalszöveg és forrásváltó | Kotta + verzióváltó lejátszó | Esti (Bányalámpa) sötét mód |
| :---: | :---: | :---: | :---: |
| ![Daloskönyv](docs/images/01_lista_vilagos.png) | ![Dalszöveg](docs/images/02_szoveg.png) | ![Kotta](docs/images/03_kotta.png) | ![Sötét mód](docs/images/04_sotet_mod_verziok.png) |

---

## Főbb funkciók

- **Teljesen offline működés:** Minden szöveg, kotta (WebP) és hangfelvétel (24 kbps VBR mono Opus) be van csomagolva az alkalmazásba – internetkapcsolat nélkül is használható szakestélyen, kiránduláson vagy próbán.
- **Több verzió egy nótához:** Sok nótához 2–8 különböző előadás érhető el (pl. *Praeses dala* – 8, *Az öreg diák dala* – 8, *Gaudeamus* – 8, *Krampampuli* – 8, *General Poppenheimer* – 8, *Dal az Elnökhöz* – 7, *Kohász Himnusz* – 7, *Öntésznóta* – 7, *Bányász Himnusz* – 6, *Erdész Himnusz* – 6 változat – köztük 34 külön jelölt **dunaújvárosi verzió**). A lejátszó alsó sávjában **egyetlen koppintással válthatsz a felvételek között**, miközben a kottát vagy a szöveget olvasod.
- **Ékezetfüggetlen gyorskeresés:** Keresés címre, alternatív címre és **dalszövegrészletre** is (a találati kártyán megmutatja a megtalált dalsort).
- **Kategóriák és szűrők:** *Himnuszok*, *Szakestélyek dalai*, *Szaknóták*, *További Bursch-nóták*, *Egyéb nóták*, *Kedvencek* + gyors szűrőgombok (`Hanggal`, `Kottával`, `2+ verzió`) és többféle rendezés (*ABC*, *Legtöbb felvétel*, *Kottás elöl*).
- **Kottanézegető:** Éles fehér kottalap (sötét módban is kényelmesen olvasható), rákoppintva teljes képernyős, kétujjas és dupla koppintásos nagyítással.
- **Több szövegverzió egy helyen:** A több szövegváltozattal vagy forrással rendelkező nótáknál (pl. *Dal az Elnökhöz* 1–3. változat, *A vén kaszás*, *Adná az ég*, *Elázott holmit szállított…*, *Hű cimborák együtt ülünk…*, *Flandorffer utca*) közvetlenül a `Szöveg` fülön, a **Szövegváltozatok** választóval válthatsz az összes elérhető változat között.
- **Egységes, hangos hangzás:** Minden felvétel 2-menetes EBU R128 hangerő-normalizálással (`-12 LUFS`, `-1.0 dBTP` csúcskorlátozással) van konvertálva, így a korábban halk felvételek is tisztán, hangosan és torzításmentesen szólnak.
- **Olvasóbarát szövegnézet:** Állítható betűméret (`A−` / `A+`), kijelölhető szöveg, egységes szólam- és refrén-kiemelés (`Szóló:`, `Kar:`, `Ref.:`, `Ref.`, `Másik fordítás:`), szövegforrás-váltó (*Nóták 2023* / *Kollegalitás*), valamint *Háttér és történet* kártya szómagyarázatokkal.
- **Lejátszási listák és lejátszási sor (Queue):** Saját lejátszási listák létrehozása, átnevezése, átrendezése és felvétel-verzió választás nótánként; gyors *Kedvencek* és *Összes hangos* lejátszás, valamint interaktív lejátszási sor (*Következőnek* / *Sor végére*, mentés listaként) és **keverés (Shuffle)**.
- **Értesítési és zárképernyős lejátszó widget:** Media3 `MediaSessionService` alapú háttérlejátszás – kikapcsolt képernyővel is tovább szól a nóta vagy a lejátszási lista, az értesítési sávban és zárképernyőn megjelenő vezérlőkkel (Előző / Lejátszás–Szünet / Következő / Ismétlés / Keverés + tekerősáv).
- **Loopolás (Ismétlés):** Egyetlen nóta (`1 dal ismétlése`) és teljes lejátszási lista (`Lista ismétlése` / `1 dal ismétlése`) végtelen ismétlése – a lejátszó sávból, a sor nézetből és közvetlenül az értesítési widgetből is kapcsolható.
- **Két téma + képernyő ébren tartása:** Meleg pergamen világos téma (*Daloskönyv*) és esti sötét téma (*Bányalámpa*), valamint bekapcsolható képernyő-ébrentartás nótázás közben.
- **Automatikus frissítés-ellenőrző:** Ha van internetkapcsolat és elérhető újabb GitHub kiadás, egy kis felugró ablak jelzi a frissítést, ahonnan egy koppintással letölthető és telepíthető az új APK – ha nincs frissítés vagy nincs internet, teljesen láthatatlan és 100%-ban offline működik.

---

## Gyors telepítés telefonra (APK)

A kész, azonnal telepíthető Android csomag letölthető a repó **[Releases](../../releases)** oldaláról (`SelmeciNotak-v1.9.5.apk`, ~120 MB).

1. Töltsd le az `.apk` fájlt az Android telefonodra (Android 8.0 / API 26 vagy újabb szükséges).
2. Nyisd meg a Fájlkezelőben, és engedélyezd az *Ismeretlen alkalmazások telepítése* opciót.
3. Telepítés után azonnal használható offline.

---

## Asztali változat (Windows és Linux)

Ugyanaz az alkalmazás, ugyanazokkal a nótákkal, szintén teljesen offline. A **[Releases](../../releases)** oldalról tölthető le azoknál a kiadásoknál, amelyekhez asztali csomag is készült:

- **Windows:** `SelmeciNotak-v<verzió>-Setup.exe`. Rendszergazdai jog nélkül települ. (A telepítő nincs aláírva, ezért a SmartScreen figyelmeztethet.)
- **Linux:** `SelmeciNotak-v<verzió>-x86_64.AppImage`. Egyetlen fájl, telepíteni nem kell, csak futtathatóvá tenni (`chmod +x`).

Széles ablakban a nótalista és a megnyitott nóta egymás mellett látszik, és a szöveg mellett ott a kotta is. A lejátszó sáv mindig az ablak alján van, hangerő-szabályzóval. Az alkalmazás itt is jelzi, ha van új kiadás, és frissíti önmagát.

| Billentyű | Művelet |
| :--- | :--- |
| `Szóköz` | Lejátszás / szünet |
| `←` / `→` | 10 másodperc vissza / előre |
| `Ctrl` + `←` / `→` | Előző / következő dal vagy verzió |
| `Ctrl` + `↑` / `↓` | Hangerő |
| `Ctrl` + `F` | Keresés |

---

## Fejlesztés és fordítás (Android Studio)

### Követelmények
- **Android Studio** (AGP 9.5+, Gradle 9.9.4, JDK 25 / Studio beépített JBR)
- **Android SDK Platform 37.0** (vagy újabb; `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37`)

### Megnyitás Android Studióban
```bash
git clone https://github.com/DozsaImreMark04/SelmeciNotak.git
```
1. Nyisd meg az Android Studióban a klónozott `SelmeciNotak` mappát (**File → Open…**).
2. Várd meg a **Gradle Sync** lefutását.
3. Indítsd el emulátoron vagy USB-n csatlakoztatott Android készüléken (**Run ▶**).

### Fordítás parancssorból (Windows PowerShell)
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat assembleRelease
```
A kész, R8-cal optimalizált Release APK helye: `app/build/outputs/apk/release/app-release.apk`.

### Asztali változat
```powershell
.\gradlew.bat :desktop:run          # indítás fejlesztés közben
.\gradlew.bat :desktop:packageExe   # Windows telepítő (csak Windowson készíthető el)
```
Linuxon a `sh gradlew :desktop:createDistributable`, majd a `sh desktop/packaging/build-appimage.sh <verzió>` készíti el az AppImage fájlt. Kiadáskor ezeket a GitHub Actions végzi el (lásd a dokumentáció 7. fejezetét).

---

## Részletes dokumentáció

A teljes műszaki és felhasználói dokumentáció (architektúra, adatmodell, hangfeldolgozó Python pipeline, új nóták hozzáadása, emulátor hangbeállítások):

- **[docs/DOKUMENTACIO.md](docs/DOKUMENTACIO.md)**

---

## Technológiák

- **Kotlin** + **Jetpack Compose** (Material 3)
- **AndroidX Media3 ExoPlayer & MediaSession** (`1.11.2`) – háttérlejátszás, értesítési lejátszó widget és megnövelt PCM `AudioTrack` puffer
- **Compose Multiplatform** – közös felület az Android- és az asztali változathoz
- **Concentus** + `javax.sound` – Opus lejátszás az asztali változatban
- **Navigation Compose** & **ViewModel / StateFlow**
- **Kotlinx Serialization** – JSON katalógus feldolgozás
- **Python 3** (`PyMuPDF`, `imageio-ffmpeg`) – daloskönyv-kinyerő, kotta-összerendelő és Opus konvertáló pipeline
