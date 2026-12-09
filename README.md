# Synapse Music 🎵✨

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android_8.0+_(API_26+)-brightgreen.svg)](https://developer.android.com)
[![Language](https://img.shields.io/badge/Kotlin-2.0+-purple.svg)](https://kotlinlang.org)
[![UI](https://img.shields.io/badge/Jetpack_Compose-Material_3-orange.svg)](https://developer.android.com/jetpack/compose)
[![Audio Engine](https://img.shields.io/badge/Media3-ExoPlayer_Hi--Res-gold.svg)](https://developer.android.com/media/media3)
[![Developer](https://img.shields.io/badge/Developer-CHFDev_(Christian_Franke)-blueviolet.svg)](#entwickler)
[![Download](https://img.shields.io/github/v/release/Chris140280/SynapseMusic?include_prereleases&label=Download&color=9D85FF)](https://github.com/Chris140280/SynapseMusic/releases/latest)

**Synapse Music** ist ein moderner, offline-fähiger Open-Source Hi-Res Musikplayer für Android, entwickelt von **CHFDev (Christian Franke)**. Er wurde speziell für Audiophile und Musikliebhaber entwickelt, die kompromisslose Audioqualität, ein modernes Material 3 Design und maximale Privatsphäre schätzen.

---

## 📥 Download & Installation

Lade die neueste APK direkt von den [GitHub Releases](https://github.com/Chris140280/SynapseMusic/releases/latest):

1. Im Release das Asset `SynapseMusic-v*-release.apk` herunterladen
2. Auf dem Android-Gerät unter **Einstellungen → Sicherheit → "Installieren unbekannter Apps"** die Berechtigung für deinen Browser/Dateimanager erlauben
3. Die APK öffnen und die Installation bestätigen

> **Hinweis:** Synapse Music ist nicht im Google Play Store verfügbar. Die App prüft beim Start automatisch auf neue Releases und bietet ein In-App-Update an.

---

## 🌟 Kernfunktionen

### 1. 📴 100% Offline & Privat
* Keine Benutzerkonten, kein Tracking, keine Werbung, keine Telemetrie.
* Lokaler Speicher-Scanner für Geräte- und SD-Karten-Musik mit Room-Caching.

### 2. 💎 Hi-Res Audio Engine
* **Unterstützte Formate:** FLAC, ALAC, WAV, AIFF, DSD (DSF/DFF), Ogg Opus, AAC, MP3.
* **Bis zu 32-Bit / 192 kHz+**: Nutzt die Media3 ExoPlayer AudioTrack-Pipeline mit aktiviertem Float-Output für bit-perfekte Audiowiedergabe.
* **Hi-Res Quality Badge**: Zeigt in der Benutzeroberfläche präzise Format, Abtastrate (kHz) und Bittiefe (16/24/32-Bit) an.
* **Hardware Audio Offload**: Schont den Akku durch direkte DSP-Decodierung auf unterstützten Chipsätzen.

### 3. 🎧 Audioausgabe (Kabel, USB-DAC & Bluetooth)
* **Klinkenbuchse (3.5mm) & Line-Out**: Automatische Erkennung und dedizierte AudioTrack-Ausgabe.
* **USB-DAC (Bit-Perfect)**: Direkte Weiterleitung von PCM-Audioströmen ohne Android-Resampling.
* **Bluetooth A2DP**: Unterstützung für Hi-Res Codecs (LDAC, aptX HD, AAC, SBC).
* **Auto-Pause (Becoming Noisy)**: Sofortige Wiedergabepause beim Abziehen des Kopfhörerkabels oder bei Bluetooth-Trennung.
* **Live Route Indicator**: Anzeige des aktuell aktiven Ausgabegeräts im Now-Playing-Screen.

### 4. 🌐 Lokaler Wi-Fi Album-Import (Ohne Cloud / Ohne Kabel)
* **Integrierter Web-Transfer-Server**: Starte den Server per Fingertipp in der App.
* **Drag-and-Drop Web-Interface**: Öffne die angezeigte IP-Adresse (z.B. `http://192.168.1.50:8080`) im Browser deines PCs oder Macs im selben WLAN.
* **Direkter Mediathek-Sync**: Hochgeladene Alben werden sofort in den Musikordner gespeichert und über den Android `MediaScanner` automatisch erfasst.

### 5. 🎨 Modernes Jetpack Compose UI
* **Material You / Material 3**: Dunkles, audiophiles Farbschema mit Akzenten.
* **Docked MiniPlayer**: Nahtlose Navigation mit permanentem Minispieler über der Tableiste.
* **Now Playing Screen**: Ausfahrbare Großansicht mit gestochen scharfem Album-Artwork, interaktiver Seekbar und Audiocodec-Badges.
* **Such- & Filterleiste**: Sofortige Filterung nach Hi-Res Audio, Titeln, Alben und Künstlern.

### 6. 📱 Homescreen Miniplayer Widget
* **Direkt auf dem Startbildschirm platzierbar**: Resizable (z. B. 4x1 oder 4x2 Zellen).
* **Vollständige Mediensteuerung**: Vorheriger Titel, Play/Pause-Umschaltung, Nächster Titel direkt vom Homescreen.
* **Echtzeit-Synchronisierung**: Automatische Anzeige des aktuellen Titels, Künstlers, Album-Artworks und Hi-Res Badges über Broadcast-Updates des PlaybackServices.
* **Ein-Klick-Sprung**: Ein Tippen auf das Widget öffnet die App sofort im aktuellen Wiedergabekontext.

---

## 🏗️ Projekt-Architektur

Das Projekt folgt einer sauberen, modularen **Clean Architecture** mit Unidirectional Data Flow (UDF):

```
SynapseMusic/
├── app/
│   └── src/main/
│       ├── AndroidManifest.xml
│       └── java/dev/chf/synapsemusic/
│           ├── SynapseApp.kt                 # Application Context & DI
│           ├── MainActivity.kt               # Jetpack Compose Host & Controller
│           ├── model/
│           │   ├── Track.kt                  # Domain-Modell Track
│           │   ├── Album.kt                  # Domain-Modell Album
│           │   ├── Artist.kt                 # Domain-Modell Künstler
│           │   ├── AudioQuality.kt           # Hi-Res Klassifizierung (Bitrate/kHz/Bit)
│           │   └── AudioRoute.kt             # Audio-Routing (Kabel, USB-DAC, BT, Speaker)
│           ├── data/
│           │   ├── db/
│           │   │   ├── AppDatabase.kt        # Room Datenbank
│           │   │   ├── TrackDao.kt           # SQLite Queries & Flow Caching
│           │   │   └── TrackEntity.kt        # Tabellenschema
│           │   ├── scanner/
│           │   │   └── MediaStoreScanner.kt  # MediaStore & MediaExtractor Scanner
│           │   └── repository/
│           │       └── MusicRepository.kt    # Single Source of Truth
│           ├── player/
│           │   ├── PlaybackService.kt        # Android Media3 MediaSessionService
│           │   ├── HiResAudioEngine.kt       # ExoPlayer Float & Offload Setup
│           │   └── AudioOutputManager.kt     # AudioDeviceCallback & Becoming-Noisy Listener
│           ├── network/
│           │   └── LocalMusicTransferServer.kt # Lokaler HTTP Server für Web-Upload
│           └── ui/
│               ├── theme/                    # Material 3 Themes, Farben & Typo
│               ├── components/
│               │   ├── HiResBadge.kt         # Goldener Hi-Res / Lossless Indikator
│               │   ├── AudioRouteChip.kt     # Geräteausgabe-Chip (Kabel/BT/DAC)
│               │   └── MiniPlayer.kt         # Kompakte untere Wiedergabeleiste
│               └── screens/
│                   ├── HomeScreen.kt         # Hauptcontainer & Navigation
│                   ├── LibraryScreen.kt      # Mediathek & Filtersuche
│                   ├── NowPlayingScreen.kt   # Großansicht Wiedergabe
│                   ├── TransferScreen.kt     # Wi-Fi Webserver Verwaltung
│                   └── SettingsScreen.kt     # Audioeinstellungen & App-Info
```

---

## 🛠️ Bauen & Entwickeln

### Voraussetzungen
* **Android Studio** (Ladybug / Meerkat oder neuer)
* **JDK 17** oder **JDK 21**
* **Android SDK**: Compile SDK `36`, Min SDK `26` (Android 8.0 Oreo+)

### Build über Kommandozeile
```bash
# Debug APK bauen
./gradlew assembleDebug

# Release APK bauen
./gradlew assembleRelease
```

---

## 📜 Lizenz & Entwickler

* **Entwickler:** **CHFDev (Christian Franke)**
* **Lizenz:** Veröffentlicht unter der [GNU General Public License v3.0 (GPL-3.0)](LICENSE).
* Open Source – Frei zur Nutzung, Anpassung und Weiterentwicklung.
* **Third-Party-Lizenzen:** Übersicht aller verwendeten Open-Source-Bibliotheken siehe [THIRD-PARTY-LICENSES.md](THIRD-PARTY-LICENSES.md).
