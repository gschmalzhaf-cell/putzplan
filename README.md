# Gideon's Putzplan

![Gideon's Putzplan Banner](docs/assets/putzplan-banner.png)

Native, selbstlernende Android-App für deinen Haushalts- und Putzplan – **komplett offline-fähig, ohne Server und ohne Account**. Alle Daten liegen lokal in einer Room-Datenbank auf deinem Gerät.

[![Releases](https://img.shields.io/github/v/release/gschmalzhaf-cell/putzplan?label=Release&color=4E9B72)](https://github.com/gschmalzhaf-cell/putzplan/releases)
[![CI](https://github.com/gschmalzhaf-cell/putzplan/actions/workflows/ci.yml/badge.svg)](https://github.com/gschmalzhaf-cell/putzplan/actions/workflows/ci.yml)

---

## Inhaltsverzeichnis

- [Neu in v2.7.0](#neu-in-v270)
- [Highlights & Features](#highlights--features)
- [Installation (APK)](#installation-apk)
- [Architektur](#architektur)
- [Entwicklung, Tests & Build](#entwicklung-tests--build)
- [Release & Changelog](#release--changelog)
- [Roadmap](#roadmap)

---

## Neu in v2.7.0

Das große **v2.7.0-Update** modernisiert die App gleichzeitig in **Technik, Intelligenz und GUI**:

- **⚙️ Technik**: AGP `9.5.3` mit Built-in Kotlin & New DSL, Kotlin `2.5.0`, KSP `2.3.16`, Compose BOM `2026.12.00` mit stabilem **Material 3 `1.5.0`**, **R8 Code- & Resource-Shrinking** für deutlich kompaktere Release-APKs, Room v3 mit Performance-Indizes & automatischem Schema-Export, **JSON-Backup (Export/Import über Android SAF)**, **vollauflösende Kamera-Aufnahmen** (`TakePicture` + `FileProvider`) mit EXIF-Korrektur abseits des Main-Threads, **smarte lokale Erinnerungen (WorkManager)** sowie **29+ automatisierte Unit-Tests** in CI & Release.
- **🧠 Intelligenz**: Ungedeckelte logarithmische Prioritäts-Engine 2.0, **echter Besuchs-Modus** (zieht Aufgaben bis +3 Tage vor & priorisiert Besuchsräume), **Urlaubs-/Pausen-Modus** & automatische **Überfällig-Entzerrung**, **Smart-Runden 2.0** (bis zu 3 gerankte Runden mit Synonym-Erkennung & Lookahead), **Synergie-Knapsack**, deutscher Freitext-**`AufgabenParser`** (*„Alle 2 Wochen Bad Spiegel 10 Min“*), **`AufgabenAssistent` 2.0** (40 Vorlagen + Raum-Extraktion), **Fuzzy-Duplikat-Schutz**, **Putzmittel-Vorrat & Einkaufsliste**, **Raum-Frische-Score & 7-Tage-Prognose** sowie reparierter & selektiver **Foto→Plan-Kopplung**.
- **🎨 GUI & UX**: Harmonische Material-3-Typografie mit Tabular Numerals (`tnum`), **WCAG-AA-geprüfter Dark Mode** inkl. **Theme-Schalter (System / Hell / Dunkel)**, entschlackte **2-Ebenen-TaskKarten** mit modernen `ModalBottomSheet`-Dialogen, **Rückgängig-Snackbar (Undo)**, animierter **Canvas-Fortschrittsring & Verlauf-Charts** (7-Tage-Aktivität, Raumverteilung, Raum-Frische, Wochenprognose) sowie maßgeschneiderte **Soft-Mint-Illustrationen** für Leer- und Erfolgszustände.

---

## Highlights & Features

### 📋 Wochenplan & Alltag
- **Dynamische Prioritäts-Engine 2.0**: Überfällige Aufgaben werden relativ zu ihrer Intervalllänge mit ungedeckelter logarithmischer Dringlichkeitskurve gewichtet.
- **Animierter Fortschrittsring & Tagesgruß**: Kompakter, wegscrollbarer Hero-Bereich mit tageszeitabhängiger Begrüßung und live animiertem Wochenfortschritt.
- **Entschlackte 2-Ebenen-TaskKarten & BottomSheets**: 1-Tipp-Erledigen mit haptischem Feedback und Live-Stoppuhr direkt auf der Karte; Details, Anleitung, Bearbeiten, Überspringen und Löschen sauber im Detail-Sheet.
- **Rückgängig-Snackbar (Undo)**: Versehentliches Abhaken, Überspringen, Löschen oder Verschieben lässt sich sofort per *„Rückgängig“* inkl. Verlauf wiederherstellen.
- **Urlaubs-/Pausen-Modus & Überfällig-Entzerrung**: Verschiebt alle Fälligkeiten um *+3 / +7 / +14 Tage* oder verteilt eine Überfällig-Lawine (≥ 4 überfällige Aufgaben) automatisch auf die nächsten Tage.
- **Später fällig im Blick**: Aufklappbarer Bereich für kommende Aufgaben sowie individuelle Raum-Filter mit pastellfarbenen, WCAG-AA-kontrastierten Badges.

### 🧠 Intelligenz & Lern-Logik
- **Adaptive Intervalle (mit Ablehnungs-Cooldown)**: Analysiert die realen Abschlussabstände (Median) und schlägt passendere Intervalle vor (*Übernehmen* / *Behalten*).
- **Gewichtetes Dauer-Lernen**: Passt Zeitschätzungen per gewichtetem gleitendem Durchschnitt an dein tatsächliches Tempo an; 3× übersprungene Aufgaben werden automatisch seltener eingeplant (bei Abschluss sauber zurückgesetzt).
- **Synergie-Zeitbudget (`5 / 10 / 20 / 30 Min.`)**: 0/1-Knapsack-Optimierung mit Raum-/Geräte-Synergiebonus, Besuchs-Modus-Beachtung und Quick-Win-Fallback.
- **Smart-Runden 2.0**: Erkennt bis zu 3 priorisierte Runden mit gleichem Hilfsmittel (inkl. Synonym-Normalisierung wie *Mopp/Wischmopp*) oder im selben Raum – inkl. Rüstzeit-Ersparnis und 1–2-Tage-Lookahead.
- **Kontext-Modi**:
  - `👋 Besuch kommt!` – zieht in den nächsten 3 Tagen fällige Aufgaben herein und priorisiert sichtbare Besuchsräume (*Flur, Bad, Gäste-WC, Wohnen, Küche*).
  - `⚡ ≤ 10 Min.` – filtert auf schnelle „Quick-Wins“ für zwischendurch.
  - `🧴 Vorrat` – aggregiert alle benötigten Putzmittel der nächsten 7 Tage mit *„Nachkaufen“*-Markierung und teilbarer Einkaufsliste.
  - `🌱 Saison-Tipp` – schlägt jahreszeitlich passende Sonderaufgaben (16 Vorlagen) mit Fuzzy-Duplikat-Filter vor.
- **Freitext-Parser, AufgabenAssistent 2.0 & Duplikat-Schutz**: Natürliche deutsche Eingaben wie *„Alle 2 Wochen Bad Spiegel 10 Min“* werden lokal geparst; 40 Offline-Vorlagen erkennen Aufgabe & Raum und warnen live bei ähnlichen bestehenden Aufgaben. Bei hinterlegtem Mistral-API-Key steht zusätzlich **„Mit KI ergänzen“** bereit.

### 📷 Foto-Analyse mit Mistral Vision
- **Vollauflösende Kamera (`TakePicture` + `FileProvider`) & Galerie (bis zu 8 Fotos)**: Hochauflösende Raumfotos mit automatischer EXIF-Orientierung und Off-Main-Thread-Downsampling (bis 1280 px, ohne Hochskalieren).
- **Automatische Aufgaben-, Raum- & Veränderungs-Erkennung**: Mistral Vision erkennt Objekte, Verschmutzungen sowie **Veränderungen zum letzten Scan** und generiert priorisierte Aufgaben inkl. Fuzzy-Duplikat-Schutz und *„Alle übernehmen“*.
- **Selektive Foto → Plan-Kopplung**: Matcht erkannte Beobachtungen gezielt auf passende Aufgaben des erkannten Raums statt pauschal alle Aufgaben zu verschieben.
- **Datenschutz**: Der Mistral API-Key wird ausschließlich lokal gespeichert und per `backup_rules.xml` / `data_extraction_rules.xml` explizit von OS-Cloud-Backups ausgeschlossen.

### 📊 Verlauf, Charts, Erinnerungen & Datensicherung
- **Visuelle Verlauf-Charts**: Animiertes 7-Tage-Aktivitätsdiagramm, proportionale Raumverteilung, **Raum-Frische-Scores (0–100 %)** und **7-Tage-Belastungsprognose** mit Überlast-Markierung.
- **Gewohnheiten, Genauigkeit & Badges**: DST-sichere (`java.time`) Auswertung von Wochen-Streak, stärkstem Putztag & Tageszeit, Zeitschätzungs-Genauigkeit sowie allen 5 Erfolgs-Meilensteinen inkl. Fortschrittsbalken.
- **Smarte lokale Erinnerungen (WorkManager)**: Opt-In-Benachrichtigungen zur Wunsch- oder gelernten Lieblingszeit (nur wenn Aufgaben fällig sind) inkl. *„In 2 Std. erinnern“*-Schlummeraktion.
- **JSON-Backup (Export & Import über SAF)**: Vollständige lokale Datensicherung aller Aufgaben, Verläufe und Scans (ohne API-Key) mit Wahl zwischen *Zusammenführen* und *Ersetzen*.
- **Markdown-Diagnose-Report**: Strukturierter Report (ohne API-Key) direkt in den Einstellungen zum Kopieren und Teilen.

---

## Installation (APK)

Die jeweils aktuelle signierte und R8-optimierte APK findest du unter **[GitHub Releases](https://github.com/gschmalzhaf-cell/putzplan/releases)**:

1. Datei `putzplan-v<version>.apk` auf das Android-Gerät herunterladen.
2. APK öffnen und installieren (ggf. *„Installation aus unbekannten Quellen“* erlauben).
3. Die App startet bewusst leer – lege Räume und Aufgaben manuell (mit Smart-Assistent/Parser) oder per Foto-Analyse an.

---

## Architektur

Die App ist in **Kotlin 2.5** mit **Jetpack Compose (Material 3 `1.5.0`)**, **Room 2.8 (Schema v3)**, **WorkManager**, **Coroutines/Flow** und **kotlinx.serialization** umgesetzt:

```text
android/app/src/
├── main/
│   ├── AndroidManifest.xml                   Permissions, FileProvider, Backup-Rules, Snooze-Receiver
│   ├── res/
│   │   ├── drawable-nodpi/illu_*.webp        Soft-Mint-Illustrationen für Leer- & Foto-Zustände
│   │   ├── values-night/themes.xml           Midnight Cold-Start-Theme (kein weißer Flash)
│   │   └── xml/                              file_paths.xml, backup_rules.xml, data_extraction_rules.xml
│   └── java/com/putzplan/app/
│       ├── MainActivity.kt                   Edge-to-Edge Host (Theme-sync) + idempotenter Crash-Handler
│       ├── data/
│       │   ├── Entities.kt                   Room-Entities (mit Indizes): Task, HistoryEntry, FotoErkenntnis
│       │   ├── PutzplanDao.kt                SQL-Queries, Undo-Helfer & Stats-Projektionen
│       │   ├── PutzplanDatabase.kt           Room-DB (Version 3, exportSchema = true, Migration 1→2→3)
│       │   ├── Repository.kt                 Transaktionale Plan-, Lern-, Undo-, Pause- & Foto-Logik
│       │   └── BackupManager.kt              JSON-Export/Import (SAF) mit Validierung & Bereinigung
│       ├── logic/
│       │   ├── Konstanten.kt                 Intervall-Definitionen (Täglich bis Jährlich)
│       │   ├── PlanLogik.kt                  Lern-Logik, Priorität 2.0, Besuch, Pause, Entzerren, Knapsack, Smart-Runden 2.0
│       │   ├── AufgabenAssistent.kt          Offline-Wissensbasis (40 Vorlagen, Score-Matching, Raum-Extraktion)
│       │   ├── AufgabenParser.kt             Deutscher Freitext-Parser (Raum, Intervall, Dauer)
│       │   ├── DuplikatErkennung.kt          Fuzzy-Duplikat-Schutz & selektives Task-/Raum-Matching
│       │   ├── VorratsLogik.kt               7-Tage-Hilfsmittel-Aggregation & Einkaufslisten-Export
│       │   ├── PlanPrognose.kt               Raum-Frische, 7-Tage-Prognose, Genauigkeit, Erinnerungs-Empfehlung
│       │   └── SaisonLogik.kt                16 jahreszeitliche Aufgaben mit Fuzzy-Duplikat-Filter
│       ├── net/
│       │   ├── MistralVisionClient.kt        Mistral Vision (Multi-Foto + Vergleich) & KI-Aufgabenergänzung
│       │   └── BildKonverter.kt              FileProvider-URIs, EXIF-Korrektur & Off-Main-Thread-Downsampling
│       ├── notifications/
│       │   ├── ReminderWorker.kt             WorkManager-Worker + Notification + Snooze-BroadcastReceiver
│       │   └── ReminderScheduler.kt          Periodische & geschlummerte lokale Erinnerungen
│       └── ui/
│           ├── PutzplanViewModel.kt          StateFlow-Orchestrierung, Undo, Backup, Reminder, ThemeMode
│           ├── PlanTab.kt                    App-Scaffold (SnackbarHost, Crossfade) & Wochenplan
│           ├── FotoTab.kt                    Vollauflösungs-Kamera, Galerie, Vision-Ergebnisse & Duplikat-Schutz
│           ├── VerlaufTab.kt                 KPIs, Charts, Gewohnheiten, Badges & gruppierter Verlauf
│           ├── Bausteine.kt                  RaumPille, FortschrittsRing/-Balken, StatKachel, LeerKarten
│           ├── Feder.kt                      Feder-Physik- & Haptik-Modifier
│           ├── components/
│           │   ├── TaskKarte.kt              Entschlackte 2-Ebenen-Aufgabenkarte
│           │   └── StatCharts.kt             Compose-Canvas-Charts (7-Tage, Räume, Frische, Prognose)
│           ├── dialogs/
│           │   ├── TaskFormSheet.kt          ModalBottomSheet für Neu/Bearbeiten (Parser, Assistent, Duplikat)
│           │   ├── TaskDetailSheet.kt        ModalBottomSheet mit Anleitung, Stoppuhr & Aktionen
│           │   └── EinstellungenSheet.kt     Theme, Erinnerungen, Urlaub, JSON-Backup, API-Key, Report
│           └── theme/                        Putzplan-Design-System (Farben WCAG-AA, Typografie tnum, Theme)
└── test/java/com/putzplan/app/               29+ JUnit-4-Unit-Tests (Logik, Parser, Duplikate, Vorrat, Backup, Bild, Reminder)
```

---

## Entwicklung, Tests & Build

### Voraussetzungen
- Aktuelles Android Studio
- **JDK 17** (oder JDK 21)
- **Android SDK 37.1** (`platforms;android-37.1`, `build-tools;36.0.0`, Min-SDK 26 / Android 8.0)
- **Gradle 9.9.4** & **AGP 9.5.3** (über `./gradlew`)

### Lokal testen & bauen
```bash
cd android
./gradlew testDebugUnitTest   # Alle JVM-Unit-Tests ausführen
./gradlew assembleDebug       # Debug-APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug        # Direkt auf verbundenem Gerät installieren
```

### Signiertes Release bauen (mit R8)
Der Release wird mit R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) optimiert und mit dem Keystore unter `keystores/putzplan-release.jks` signiert; das Passwort wird über `ANDROID_KEYSTORE_PASSWORD` übergeben (in GitHub Actions als Secret hinterlegt):

```bash
cd android
ANDROID_KEYSTORE_PASSWORD=... ./gradlew assembleRelease
# Signierte APK: app/build/outputs/apk/release/app-release.apk
```

---

## Release & Changelog

Releases werden vollautomatisch über [`.github/workflows/release.yml`](.github/workflows/release.yml) getestet, gebaut und veröffentlicht, sobald ein Tag `vX.Y.Z` gepusht wird:

1. `versionCode` und `versionName` in `android/app/build.gradle.kts` erhöhen.
2. Änderungen per Pull Request (mit grünem CI-Check `testDebugUnitTest` + `assembleDebug`) auf `main` mergen und Tag setzen (`git tag vX.Y.Z && git push origin vX.Y.Z`).
3. Der Workflow führt `testDebugUnitTest` aus, baut die signierte R8-Release-APK, generiert über [`scripts/changelog.sh`](scripts/changelog.sh) ein gruppiertes Changelog (`feat` / `fix` / `chore` / `docs`) und veröffentlicht beides als GitHub Release.

Manuelles Nachpflegen eines Changelogs:
```bash
scripts/changelog.sh v2.7.0 > /tmp/changelog.md
gh release edit v2.7.0 --repo gschmalzhaf-cell/putzplan --notes-file /tmp/changelog.md
```

---

## Roadmap

### ✅ Bereits umgesetzt (bis v2.7.0)
- [x] **Smarte Benachrichtigungen (WorkManager)** – lokale Erinnerungen zur Wunsch- oder gelernten Lieblings-Putzzeit inkl. *„In 2 Std. erinnern“*-Schlummeraktion
- [x] **Backup & Export/Import (JSON)** – lokale Datensicherung über Android Storage Access Framework (SAF) ohne API-Key
- [x] **Rückgängig-Snackbar (Undo)** – sofortiges Rückgängigmachen nach Abhaken, Überspringen, Löschen oder Plan-Verschiebung
- [x] **Putzmittel- & Vorrats-Check** – 7-Tage-Hilfsmittel-Übersicht mit *„Nachkaufen“*-Markierung & teilbarer Einkaufsliste
- [x] **Urlaubs- & Krankheits-Modus + Überfällig-Entzerrung** – Plan um *+3 / +7 / +14 Tage* pausieren oder Überfällig-Lawinen automatisch verteilen
- [x] **Automatisierte Unit-Tests in CI** – JUnit-4-Suite für Planlogik, Intelligenz, Parser, Duplikate, Vorrat, Backup, Bildkonverter & Reminder direkt in `ci.yml` und `release.yml`
- [x] **R8 / Code- & Resource-Shrinking** – `isMinifyEnabled = true` & `isShrinkResources = true` mit geprüften ProGuard-Regeln
- [x] **Room-Schema-Export & Indizes** – `exportSchema = true` (Schema v3) mit `MIGRATION_1_2` und `MIGRATION_2_3`
- [x] **Vollauflösende Kamera-Aufnahmen (`TakePicture` + `FileProvider`)** – inkl. EXIF-Orientierung und Off-Main-Thread-Verarbeitung

### 🔭 Nächste Ideen (ab v2.8.0+)
- [ ] **Home-Screen-Widget (Jetpack Glance)**: Zeigt die 3 dringendsten Aufgaben + Wochenfortschritt direkt auf dem Startbildschirm – mit 1-Tipp-Abhaken ohne die App zu öffnen.
- [ ] **Spracheingabe für Aufgaben**: Mikrofon-Button direkt vor dem neuen `AufgabenParser`, um Aufgaben wie *„Alle 2 Wochen Bad spiegeln, 10 Minuten“* per Sprache anzulegen.
- [ ] **Wetter-Kontext (optional)**: Lokaler Wetter-Check (z. B. Open-Meteo, ohne API-Key) für Hinweise wie *„Heute trocken & bewölkt – ideal zum Fensterputzen“*.
- [ ] **Automatisierte Room-Migrationstests (Instrumented)**: Migration `1→2→3` zusätzlich mit `MigrationTestHelper` gegen die exportierten Schema-JSONs absichern.
