# FatCat IPTV Player (Android)

[中文说明](README.md) | English

A lightweight Android IPTV player for **M3U playlists** and **XMLTV EPG**, built for TV boxes, tablets and phones — driven by a remote control or by touch. The release APK is about **2.7 MB**.

> **This repository contains no playlist, channel list or EPG endpoint.** On first launch, open Settings and enter **your own** M3U URL. This is a player only: it does not provide, host or distribute any content.

**Download:** [latest APK](https://github.com/finebear-lang/iptv-player-android/releases/latest) — requires Android 6.0 or newer (see below)

![Main screen](screenshots/app1.png)

## Requirements

**Android 6.0 (API 23) or newer.** Older versions fail to install with a bare "App not installed".

The floor comes from the player engine, not the UI: Media3 / ExoPlayer 1.11 itself requires API 23.

**Android 4.x TVs are not supported.** Beyond not installing, they generally cannot play this kind of content:

- 4.x-era SoCs have no HEVC hardware decoding, so H.265 channels give a black screen or audio only
- Android 4.4 and below do not enable TLS 1.2 by default, so HTTPS playlists fail the handshake
- Old chipsets drop frames decoding 1080p HLS

If you are stuck on a 4.x TV, an Android 9+ box (a few dozen dollars, with HEVC hardware decoding) is far cheaper than porting this app backwards.

## Features

- **M3U subscriptions** — standard M3U / M3U8 playlists, grouped by `group-title`
- **XMLTV EPG** — programme guide linked to the channel list, switchable by date
- **Search** — filter by channel or group name as you type
- **Player** — Media3 ExoPlayer with HLS, automatic retry on failure
- **Responsive layout** — two columns on phones, three on tablets and TV; player goes fullscreen
- **Remote-friendly** — focus highlight and D-pad navigation throughout
- **Dead-source filtering** — skips obviously invalid entries so the list stays usable
- **Local cache** — playlists and EPG cached for a fast cold start
- **Multi-source channels** — entries sharing a `tvg-id` merge into one channel holding all its URLs; the player shows a source switcher and falls back automatically after two failed retries
- **Programme info bar** — the player shows the current and next programme from the EPG, limited to today's schedule
- **AI programme summaries** (optional) — long-press a programme for a one-line summary from Grok
- **Privacy tightened by default** — system backup off, the API domain pinned to TLS, internal screens not exported
- **Small package** — R8 and resource shrinking since 1.35 cut the release APK from 9.5 MB to 2.7 MB

## AI programme summaries (Grok API)

EPG descriptions are usually either a wall of marketing copy or empty. Long-press any programme and the app sends its title and description to Grok, which returns a summary under 40 characters. Results are cached per programme, so each one is billed once.

Requests run **serially on a single worker thread**; long-pressing the same programme twice reports "generating" instead of sending a second request, so nothing is billed twice.

Setup:

1. Create an API key at [console.x.ai](https://console.x.ai) (starts with `xai-`)
2. In the app: Settings → `Grok API Key` → save
3. Long-press a programme in the EPG list

Implementation notes: uses xAI's **Responses API** (`https://api.x.ai/v1/responses`) with `grok-4.20-non-reasoning`. That model is deliberately non-reasoning — a one-line summary should not wait on chain-of-thought — and costs $1.25/M input tokens, $2.50/M output. The key lives in local `SharedPreferences`, requests go only to `api.x.ai` with no relay in between. System backup is disabled as of 1.35, so the key cannot leave the device through Google Drive backup or `adb backup`. Leave the field blank and the feature is inert; everything else keeps working.

<img src="screenshots/ai-summary.png" width="300" alt="Long-press a programme to get an AI summary">

## Privacy and security

| | |
|---|---|
| System backup | `android:allowBackup="false"` — without it the API key, playlist URLs and EPG cache ride along into Google Drive auto-backup or `adb backup` |
| Transport | Playlists may be plain http, so cleartext stays allowed; `api.x.ai` — the only host that ever sees the key — is pinned to TLS via `network_security_config`, so a mistyped endpoint cannot downgrade it |
| Key | Local `SharedPreferences`, supplied by the user; never bundled, never relayed, never uploaded. Empty value means the feature is inert |
| Server retention | Requests set `"store": false` |
| Exported components | Everything except the launcher is `exported="false"`; other apps cannot open the EPG, player or settings directly |

## Screenshots

| Channel list | Player |
|---|---|
| ![list](screenshots/app1.png) | ![player](screenshots/app3.png) |

## Build

Requires **JDK 17** and the **Android SDK** (compileSdk 36). Release builds enable R8 minification and resource shrinking.

```bash
git clone https://github.com/finebear-lang/iptv-player-android.git
cd iptv-player-android

# Point Gradle at your SDK
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

Install to a device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Usage

1. Launch the app — it opens Settings automatically on first run
2. Enter your M3U playlist URL (e.g. `https://example.com/playlist.m3u`)
3. Optional: enter an EPG URL (XMLTV format, e.g. `https://example.com/epg.xml`)
4. Save, go back, and the list loads

Playlist and EPG URLs are stored only in local `SharedPreferences`; they are never uploaded anywhere.

## Project layout

```
app/src/main/java/com/iptv/player/
├── MainActivity.java     channel list, groups, search
├── PlayerActivity.java   player (Media3)
├── EpgActivity.java      programme guide
├── SettingsActivity.java playlist and key settings
├── AboutActivity.java    about screen
├── M3uParser.java        M3U parsing + dead-source filtering
├── EpgParser.java        XMLTV parsing
├── Loader.java           network fetch + local cache
├── GrokClient.java       Grok API calls (programme summaries)
├── Store.java            preferences storage
└── *Adapter.java         list adapters
```

## Tech stack

- Java 17 / AndroidX
- Media3 ExoPlayer 1.11.1 (including HLS)
- Gson 2.11 (parsing Grok API responses)
- AppCompat + Material + RecyclerView
- minSdk 23 (Android 6.0) / targetSdk 35

## Changelog

| When | Version | What changed |
|---|---|---|
| 2026-12-06 16:22 | **1.34** | Multi-source channels with source switching; player info bar (current / next programme); larger player text; Media3's built-in controller disabled |
| 2026-12-05 19:26 | 1.33 | APK now named `FatCat-IPTV-<version>.apk` so it cannot be confused with the private build |
| 2026-12-05 19:14 | 1.33 | System requirement documented in README and About screen; English README added |
| 2026-12-05 18:33 | 1.32 | Summary model corrected to `grok-4.20-non-reasoning` (the first candidate was never published in the official model list) |
| 2026-12-05 18:28 | 1.32 | AI programme summaries via the Grok Responses API, cached per programme |
| 2026-12-05 18:18 | 1.31 | CI builds only on code changes, docs-only commits are skipped |
| 2026-12-05 18:06 | 1.0 | First version: M3U subscriptions, XMLTV EPG, Media3 playback, dead-source filtering |

## Acknowledgements

- [akiralereal/iptv](https://github.com/akiralereal/iptv) (GPL-3.0) — the M3U and XMLTV field conventions in this client were written against the output format of self-hosted distribution systems like this one. This project is an independent implementation and contains none of its code. If you need a server to produce your own playlist URL, deploy one separately.

## Disclaimer

This project is a **player client** only. It does not include, store or distribute any audio, video or playlist source. Users must supply their own lawful sources and are responsible for compliance with local law. The author is not responsible for any third-party content.

## License

[MIT](LICENSE)
