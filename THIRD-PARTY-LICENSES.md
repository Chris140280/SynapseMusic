# Third-Party Licenses

Synapse Music is licensed under the GNU General Public License v3.0 (see [LICENSE](LICENSE)).
This document lists the third-party open-source libraries used and their licenses.
All listed licenses are compatible with GPL-3.0.

## AndroidX / Google Libraries — Apache License 2.0

| Library | Version | License |
|---|---|---|
| androidx.core:core-ktx | 1.15.0 | Apache-2.0 |
| androidx.lifecycle:lifecycle-runtime-ktx | 2.8.7 | Apache-2.0 |
| androidx.lifecycle:lifecycle-viewmodel-compose | 2.8.7 | Apache-2.0 |
| androidx.activity:activity-compose | 1.9.3 | Apache-2.0 |
| androidx.compose (BOM, ui, ui-graphics, ui-tooling, material3, navigation-compose) | 2024.11.00 / 2.8.4 | Apache-2.0 |
| androidx.compose.material:material-icons-extended | 1.7.5 | Apache-2.0 |
| androidx.media3 (exoplayer, session, common, extractor, hls) | 1.5.0 | Apache-2.0 |
| androidx.room (runtime, ktx, compiler) | 2.6.1 | Apache-2.0 |
| androidx.test (junit, espresso, ui-test) | 1.2.1 / 3.6.1 | Apache-2.0 |

License text: https://www.apache.org/licenses/LICENSE-2.0

## Kotlin / JetBrains — Apache License 2.0

| Library | Version | License |
|---|---|---|
| org.jetbrains.kotlin (language & Gradle plugin) | 2.2.10 | Apache-2.0 |
| org.jetbrains.kotlinx:kotlinx-coroutines-core | 1.9.0 | Apache-2.0 |
| org.jetbrains.kotlinx:kotlinx-coroutines-android | 1.9.0 | Apache-2.0 |

## Coil — Apache License 2.0

| Library | Version | License |
|---|---|---|
| io.coil-kt:coil-compose | 2.7.0 | Apache-2.0 |

## Ktor — Apache License 2.0

| Library | Version | License |
|---|---|---|
| io.ktor:ktor-server-core-jvm | 2.3.12 | Apache-2.0 |
| io.ktor:ktor-server-netty-jvm | 2.3.12 | Apache-2.0 |
| io.ktor:ktor-server-cors-jvm | 2.3.12 | Apache-2.0 |

(Netty embedded in ktor-server-netty is also Apache-2.0.)

## JUnit — Eclipse Public License 2.0 (test scope only)

| Library | Version | License |
|---|---|---|
| junit:junit | 4.13.2 | EPL-2.0 |

EPL-2.0 is OSI-approved and GPL-3.0-compatible; JUnit is only used for unit tests
and is not shipped in the release APK.

## External Services (no code dependency, data only)

| Service | Purpose | License of service |
|---|---|---|
| MusicBrainz | Album metadata lookup | CC0 / open data |
| Cover Art Archive | Album cover images (front cover) | CC0 / public domain |
| Deezer Public API | Album cover fallback, artist images, genre/year metadata | Deezer public API terms (free, keyless) |
| iTunes Search API | Album cover fallback (high-res) | Apple public API terms |
| Wikimedia Commons API | Artist images fallback | API CC0; images under per-file free licenses (CC-BY / CC-BY-SA / PD) |
| Radio-Browser.info | Radio station directory | CC0 / open data |

---

Copyright (C) 2026 CHFDev (Christian Franke) — Synapse Music
SPDX-License-Identifier: GPL-3.0-only
