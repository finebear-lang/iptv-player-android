# FatCat IPTV Player (Android)

[中文说明](README.md) | English

[![Build APK](https://github.com/finebear-lang/iptv-player-android/actions/workflows/build.yml/badge.svg)](https://github.com/finebear-lang/iptv-player-android/actions/workflows/build.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

A lightweight Android IPTV player for **M3U playlists** and **XMLTV EPG**, built for TV boxes, tablets and phones — driven by a remote control or by touch. The release APK is about **2.8 MB**.

> ⚠️ **This repository contains no playlist, channel list or EPG endpoint.** On first launch, open Settings and enter **your own** M3U URL. This is a player only: it does not provide, host or distribute any content.

**Download:** [latest APK](https://github.com/finebear-lang/iptv-player-android/releases/latest) — requires Android 6.0 or newer

## Features

- **M3U subscriptions** — standard M3U / M3U8 playlists, grouped by `group-title`; handles GBK/GB18030 and gzip, and honours `#EXTVLCOPT` User-Agent / Referer; attributes may use double quotes, single quotes or no quotes, and commas inside quotes do not break the channel name
- **XMLTV EPG** — programme guide converted from +0800/UTC to local time; falls back to `<channel><display-name>` when `tvg-id` is missing or inconsistent; linked channel list, EPG and player, switchable by date
- **Radio stations** — honours `radio="true"` in the M3U; radio channels get a dedicated player with a sound-wave/spectrum visual, automatic detection of HLS vs progressive audio, automatic reconnect after errors or stalled buffering, and source failover after repeated failures
- **Search** — filter by channel or group name across all groups; results show their group
- **Player** — Media3 ExoPlayer with HLS, automatic retry on failure; each source sends the User-Agent / Referer declared in the playlist; handles audio focus (pauses for calls/other players) and pauses on headphone unplug
- **Responsive layout** — two columns on phones, three on tablets and TV; fullscreen respects the device (phones return to portrait; tablets/TV started in landscape return to the system orientation); the radio page re-flows when the orientation changes
- **Remote-friendly** — focus highlight and D-pad navigation throughout; hidden top/bottom bars are not clickable or focusable
- **Dead-source filtering** — skips only the known Migu numeric-ID dead sources (judged by Migu host, `/proxy/` path or channel name), without dropping ordinary numeric paths
- **Local cache** — cached content shows first; background conditional refresh (ETag/Last-Modified), throttled to once per 5 minutes, with atomic writes; caches are keyed by playlist URL and download/parse run off the main thread; changing the URL or clearing EPG invalidates old requests and in-memory data
- **Multi-source channels** — entries sharing a `tvg-id` merge into one channel holding all its URLs, each with its own request headers; the player shows a source switcher and falls back automatically after failures for both video and radio
- **Programme info bar** — the player shows the current and next programme from the EPG, refreshed every 30 seconds, including programmes crossing midnight
- **Live “on now” refresh** — the main list and EPG recalculate the current programme every 30 seconds and update across programme boundaries
- **AI programme summaries** (optional) — long-press a programme for a one-line summary from Grok; results are written to cache before display, and closing the “generating” dialog suppresses the result popup
- **Privacy tightened by default** — system backup and device migration off (Android 12+ `dataExtractionRules`), Grok key encrypted with Android Keystore, the API domain pinned to TLS and re-checked before every request, and the app's own screens not exported (see below)
- **Small package** — R8 and resource shrinking since 1.35, release APK about 2.8 MB

## Screenshots

| Channel list | Player |
|---|---|
| ![list](screenshots/app1.png) | ![player](screenshots/app3.png) |

## Requirements

**Android 6.0 (API 23) or newer.** Older versions fail to install with a bare "App not installed".

The floor comes from the player engine, not the UI: Media3 / ExoPlayer 1.11 itself requires API 23.

**Android 4.x TVs are not supported.** Beyond not installing, they generally cannot play this kind of content:

- 4.x-era SoCs have no HEVC hardware decoding, so H.265 channels give a black screen or audio only
- Android 4.4 and below do not enable TLS 1.2 by default, so HTTPS playlists fail the handshake
- Old chipsets drop frames decoding 1080p HLS

If you are stuck on a 4.x TV, an Android 9+ box (with HEVC hardware decoding) is far cheaper than porting this app backwards.

## Usage

1. Launch the app — on first run, when no playlist URL has been saved yet, it opens Settings automatically
2. Enter your M3U playlist URL (e.g. `https://example.com/playlist.m3u`)
3. Optional: enter an EPG URL (XMLTV format, e.g. `https://example.com/epg.xml`)
4. Save, go back, and the list loads; clearing the playlist URL later makes the main screen prompt you to open Settings

Playlist and EPG URLs are stored in local `SharedPreferences`; the Grok key is stored separately, encrypted with Android Keystore; neither is uploaded anywhere.

## Permissions

The app declares the permissions below (no storage, location, phone, camera or microphone permissions):

| Permission | Purpose |
|---|---|
| `INTERNET` | Fetch playlists/EPG, play audio/video, call the Grok API |
| `WAKE_LOCK` | Keep the device awake during playback |
| `ACCESS_NETWORK_STATE` | Network state checks by AndroidX / Media3 libraries (merged from dependencies) |
| `com.iptv.player.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Signature-level permission generated by AndroidX to protect non-exported dynamic receivers inside the app |

## AI programme summaries (Grok API)

EPG descriptions are usually either a wall of marketing copy or empty. Long-press any programme and the app sends its title and description to Grok, which returns a summary under 40 characters. Results are cached per programme, so each one is billed once; the summary cache keeps at most 200 entries.

Requests run **serially on a single worker thread**; long-pressing the same programme twice reports "generating" instead of sending a second request, so nothing is billed twice.

<img src="screenshots/ai-summary.png" width="300" alt="Long-press a programme to get an AI summary">

Setup:

1. Create an API key at [console.x.ai](https://console.x.ai) (starts with `xai-`)
2. In the app: Settings → `Grok API Key` → save
3. Long-press a programme in the EPG list

Implementation notes: uses xAI's **Responses API** (`https://api.x.ai/v1/responses`) with the non-reasoning `grok-4.20-non-reasoning` model currently configured in the code (a one-line summary should not wait on chain-of-thought; model names and pricing are subject to xAI's official docs, adjust in `GrokClient.java` if needed). The key is encrypted with an AES/GCM key from the Android Keystore and stored locally; before every request `GrokClient` also checks that the endpoint is `https://api.x.ai/...`. Requests go only to `api.x.ai` with no relay in between. Leave the field blank and the feature is inert; everything else keeps working.

## Privacy and security

| Item | What it does | Why |
|---|---|---|
| System backup / device migration | `android:allowBackup="false"`, `android:fullBackupContent="false"` and `android:dataExtractionRules="@xml/data_extraction_rules"` (excludes everything from cloud backup and device-to-device transfer) | Otherwise the API key, playlist URLs and EPG cache would ride along into Google Drive auto-backup, `adb backup`, or an Android 12+ device-to-device transfer |
| Transport | Playlists may be plain http, so cleartext stays allowed; `api.x.ai` — the only host that ever sees the key — is pinned to TLS via `network_security_config`, and `GrokClient` re-checks that the endpoint is `https://api.x.ai` before each request | IPTV sources are often plain http; Android's network security config only applies when the host matches, so the code validates host and scheme again to avoid sending the key to a cleartext or foreign endpoint |
| Key | Encrypted with an AES/GCM key from the Android Keystore and stored locally; supplied by the user | Never bundled, never relayed, never uploaded; an old plaintext key in `SharedPreferences` is migrated and removed on first read |
| Server retention | Requests set `"store": false` | Keeps summary content out of server-side storage |
| Exported components | The app's own EPG, player, settings and about screens are `exported="false"`; only `MainActivity` is exported | Other apps cannot open those screens. `ProfileInstallReceiver` in the manifest is the exported receiver supplied by the AndroidX ProfileInstaller library, not an app screen |

## Build

Requires **JDK 17** and the **Android SDK** (compileSdk 36). Release builds enable R8 minification and resource shrinking.

```bash
git clone https://github.com/finebear-lang/iptv-player-android.git
cd iptv-player-android

# Point Gradle at your SDK
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew testDebugUnitTest
./gradlew assembleRelease
# Output (unsigned): app/build/outputs/apk/release/FatCat-IPTV-<version>.apk
```

- Java 17 / AGP 8.10.0 / Gradle 8.11.1 (wrapper included)
- minSdk 23 (Android 6.0), targetSdk 35, compileSdk 36

### Signing

The repository ships **no signing key**, so without local signing properties `assembleRelease` produces an unsigned APK. Sign it with your own certificate before publishing:

```bash
zipalign -p -f 4 app/build/outputs/apk/release/FatCat-IPTV-<version>.apk aligned.apk
apksigner sign --ks your.jks --ks-key-alias <alias> \
  --out FatCat-IPTV-<version>.apk aligned.apk
apksigner verify --print-certs FatCat-IPTV-<version>.apk
```

> Releases from 1.35 onward use a proper release certificate. **1.34 and earlier were signed with a debug certificate**, so upgrading from those requires uninstalling first.

### CI

`.github/workflows/build.yml` runs `testDebugUnitTest`, builds both debug and release variants on every code push / PR, prints their sizes and renames release artifacts by their actual signature type; docs-only commits are skipped.

## Project layout

```
app/src/main/java/com/iptv/player/
├── MainActivity.java     channel list, groups, cross-group search, live “on now”
├── PlayerActivity.java   player (Media3, video and radio modes)
├── EpgActivity.java      EPG, channel/day index, AI summary entry
├── SettingsActivity.java playlist and Grok key settings
├── AboutActivity.java    about screen (version + build date)
├── ContentRepository.java shared playlist/EPG repository (background parse, per-URL cache, throttle)
├── Loader.java           network fetch + conditional refresh + local cache
├── ContentCodec.java     gzip decompression + charset detection + size limit
├── M3uParser.java        M3U parsing + radio flag + dead-source filtering
├── EpgParser.java        XMLTV parsing + time-zone conversion + display-name
├── EpgGuide.java         EPG index and channel-name fallback matching
├── Channel.java          channel and its multiple sources
├── Source.java           playlist source and its request headers
├── Program.java          programme entry
├── SecretStore.java      Android Keystore AES/GCM encrypted storage
├── GrokClient.java       Grok API calls (programme summaries)
├── RadioVisualizerView.java radio-page visualiser
├── Store.java            preferences and summary cache
└── *Adapter.java         list adapters

app/src/test/java/com/iptv/player/   31 JVM unit tests
```

## Design notes

A review against Apple's eight HIG principles was done around 1.37; see [docs/design.md](docs/design.md).

## Tech stack

- Java 17 / AndroidX
- Media3 ExoPlayer 1.11.1 (including HLS and progressive audio)
- Gson 2.11 (parsing Grok API responses)
- AppCompat + Material + RecyclerView
- R8 (release minification + resource shrinking)
- minSdk 23 (Android 6.0) / targetSdk 35

## License

[MIT](LICENSE) — use it, change it, redistribute it; keep the copyright notice.

## Boundaries (plain talk)

- Player only: no channels or guides are provided, hosted or distributed. You supply the source and you carry the compliance responsibility.
- The AI summary is a summary: the model can misread, and it can invent. It compresses an existing description; it cannot tell you what the programme will actually contain.
- Source switching is best effort: the player sends only the User-Agent / Referer declared via `#EXTVLCOPT`; it does not forge headers or bypass regional or other access controls.
- Playback depends on the device: H.265, 4K and high-bitrate streams can still stutter on low-end boxes.
- Playlist/EPG fetch sends a common browser User-Agent by default, but a per-subscription Referer cannot be configured in the UI; servers requiring special headers may return 403.

## Verified / not verified

**Verified (1.56, versionCode 30):** 39 JVM unit tests pass (new `RelayLinesTest` with 8 cases: URL query/fragment preservation, old `line` replacement, `active` parsing, single-source line-failure fallback); `lintDebug` passes with 0 errors (119 pre-existing warnings); `assembleRelease`, R8 and release signing checked for all three editions (certificate `0ffad53a…5f09eb`); manifest checks (`allowBackup=false`, `fullBackupContent=false`, `dataExtractionRules` excluding cloud backup and device transfer, `api.x.ai` pinned to TLS, app-owned screens not exported); artifacts: `FatCat-IPTV-1.56.apk` 2,813,223 B sha256 `56206d0e…6850`, `facai-tv-1.56.apk` 3,076,452 B sha256 `687c78fe…62f8`, `facai-cat-vip-1.56.apk` 3,068,239 B sha256 `81e712bb…dbfe`.

**Verified on device (1.53, 2026-12-24):** private build `com.facai.tv` (same code as the clean build, only the playlist URL is built in) was installed in place on a Xiaomi M332BF / Android 17 phone and a Xiaomi Pad 25079RPDCC / Android 17 tablet.

- Phone: launches in 153 ms with 1150 channels; searching `CCTV` returns 35 channels with group labels; the CCTV5体育 EPG lists 54 programmes and highlights “正在播出 21:30-22:35 体育世界”, scrolled into place; the player recovered from a source-1 error by switching to source 2/2 without a crash (retry/switch callbacks safe); CNR-1 中国之声 shows the radio page with “正在播放 · 广播” and the spectrum; saving a Grok key in Settings survives a re-open (encrypted round-trip) and clearing it restores the empty state.
- Tablet: landscape main screen with 1149 channels; searching `CCTV` gives 35 with group labels; the EPG highlights the same “正在播出 21:30-22:35 体育世界”; CCTV5体育 plays on source 2/2 with working controls (换源 2/2, 退出全屏, next programme 22:35); the CNR-1 radio page has no overlap in landscape.
- Clean build 1.53 was installed in place on both devices (same code, no built-in URL; not launched separately).

**Verified on device (historical versions):**

- Xiaomi M332BF / Android 17, 2026-12-20, 1.43: portrait launch and the 884-channel list work; cross-group search for `CCTV` returned 33 channels with their group labels; the EPG highlighted “正在播出 13:35-13:50 味解乡愁”; EPG search for `CNR` worked; EPG → 辽宁广播 → 大连交通广播 → 文艺大连 opened the radio player showing “正在播放 · 广播” with the sound-wave/spectrum visual; CNR-1 中国之声 opened from main-list search and played.
- Xiaomi Pad 25079RPDCC / Android 17, 2026-12-20, 1.52: landscape main screen (group column + three-column grid), EPG and radio page layouts work; after rotating the radio page from portrait to landscape the title/status block returns to the middle instead of overlapping the spectrum.

**Not verified:** the 1.56 review fixes (line fallback/refresh, URL parameters, UA/Referer, dataExtractionRules, lint fixes) pass unit tests, `lintDebug` and all three release builds but have not been regressed on a device, and CI has not yet run for 1.56; among the 1.53 changes, legacy plaintext Grok-key migration (the test devices had no stored key), audio focus (calls/other apps), hidden bars not clickable, fullscreen exit orientation, the 30-second live EPG refresh and the empty-address state still lack device regression; radio reconnect/stalled-buffering behaviour, HLS/progressive detection edge cases, GBK/gzip playlists and `#EXTVLCOPT` UA/Referer sources, and cache-first/background refresh details have not been individually re-tested on device; the Grok summary has not been run with a real key.

## Changelog

| When | Version | What changed |
|---|---|---|
| 2026-12-26 | **1.56** | Fix the 1.55 review findings: a failed manually selected line falls back to automatic selection and refreshes the line list; every "Switch source" tap re-queries `lines=1`, shows the CDN host and the currently active line (parses `active`); line queries send the source User-Agent/Referer; `linesQueryUrl`/`appendLineParam` keep the original query and fragment and replace old parameters without `&&` (extracted to `RelayLines`, 8 new unit tests); Android 12+ `dataExtractionRules` excludes cloud backup and device transfer; Media3 `@OptIn` lint errors fixed and `lintDebug` added to CI; retry scheduled on resume after a background error; line responses capped at 1MB; version 1.56 (versionCode 30) |
| 2026-12-26 | **1.55** | WebSports match streams can now switch CDN lines manually: the player's "Switch source" button works on single-source channels too and opens a dialog listing the live lines the server found (resolution, segment count and buffering window in seconds), with automatic or a specific line; the server adds `/relay/websports-<id>.m3u8?lines=1` (line list) and `?line=<host>` (force a line); version 1.55 (versionCode 29) |
| 2026-12-24 | **1.53** | Comprehensive review fixes: numeric M3U paths no longer over-filtered; quote-aware attribute parsing; settings reset keeps the Grok key and the playlist address can be cleared; retry/source-switch callbacks invalidated by lifecycle and sequence; radio sources fail over after repeated errors; shared playlist/EPG repository with background parsing, per-URL caches, persisted 5-minute throttle and clearing EPG state when the URL is removed; EPG display-name fallback and channel/day index; 64MB download/decompression limit; fullscreen exit orientation, audio focus, hidden bars not clickable; live “on now” refresh every 30s on main/EPG screens; Grok summaries cached before UI and no popup after the user closes the dialog, summary cache capped at 200; About release date injected by the build; UTF-8/GBK mislabelling fixed; Grok key encrypted with Android Keystore AES/GCM and endpoint validated; unit tests increased to 31 |
| 2026-12-20 | **1.52** | Version number aligned to 1.52 (versionCode 26); fixed the radio-page title/status block not repositioning after orientation changes and overlapping the spectrum/bottom programme bar; spectrum bars now leave room for the bottom programme bar in landscape; README corrected for build tools, CI unit tests, project layout and on-device verification status |
| 2026-12-20 | **1.43** | Radio support: parse `radio="true"`, strip private-use glyphs from names, rewrite radio sources to the proxy path, detect HLS vs progressive audio, reconnect on end/error/stalled buffering; dedicated radio player with sound-wave/spectrum visualisation; fixed the radio flag not being passed from the EPG screen; build tools upgraded to AGP 8.10.0 / Gradle 8.11.1 |
| 2026-12-17 | **1.40** | **Fix 1.39 crash on portrait phones/tablets**: `layout-port/item_channel.xml` was missing `channelGroup`, so `ChannelAdapter` NPE'd on `TextView.setText` (landscape TVs were unaffected). Ported layout added the view; `ChannelAdapter` now null-checks the three bound views |
| 2026-12-17 | **1.39** | Cache-first playlists/EPG with background ETag/Last-Modified refresh (5-minute throttle, atomic writes); cross-group search showing the group; M3U GBK/GB18030, gzip and `#EXTVLCOPT` User-Agent/Referer; XMLTV time zones and midnight-crossing programmes; periodic player programme bar and improved source fallback |
| 2026-12-12 | **1.38** | EPG now scrolls to and highlights the currently airing programme (start-inclusive, end-exclusive; falls back to the next one); extracted `EpgParser.indexOfNow` with 7 unit tests |
| 2026-12-11 | **1.37** | Design review: single primary action; button contrast 3.94 → 5.51; focus ring instead of solid fill; 48dp group targets; fixed two API calls that crashed on Android 6 |
| 2026-12-10 19:45 | **1.36** | Release signing wired into the build: keystore path and passwords are read from the local `~/.gradle/gradle.properties` and **never ship with the repo**; `*.jks` / `*.keystore` are now git-ignored. Falls back to the debug key when no keystore is present; CI artifacts are renamed by actual signature type (`-UNSIGNED` / `-DEBUG-SIGNED`) so they cannot be mistaken for a release build |
| 2026-12-10 | **1.35** | Privacy hardening: system backup off, `api.x.ai` pinned to TLS, internal screens no longer exported; R8 + resource shrinking, release APK 9.5 MB → 2.8 MB; Grok requests serialised and de-duplicated; switched to a proper release certificate (older installs must be uninstalled) |
| 2026-12-06 16:22 | **1.34** | Multi-source channels with source switching; player info bar (current / next programme); larger player text; Media3's built-in controller disabled |
| 2026-12-05 19:26 | 1.33 | APK now named `FatCat-IPTV-<version>.apk` so manual builds cannot be confused with release artifacts |
| 2026-12-05 19:14 | 1.33 | System requirement documented in README and About screen; English README added |
| 2026-12-05 18:33 | 1.32 | Summary model corrected to `grok-4.20-non-reasoning` (the first candidate was never published in the official model list) |
| 2026-12-05 18:28 | 1.32 | AI programme summaries via the Grok Responses API, cached per programme |
| 2026-12-05 18:18 | 1.31 | CI builds only on code changes, docs-only commits are skipped |
| 2026-12-05 18:06 | 1.0 | First version: M3U subscriptions, XMLTV EPG, Media3 playback, dead-source filtering |

## Acknowledgements

- [akiralereal/iptv](https://github.com/akiralereal/iptv) (GPL-3.0) — the M3U and XMLTV field conventions in this client were written against the output format of self-hosted distribution systems like this one. This project is an independent implementation and contains none of its code. If you need a server to produce your own playlist URL, deploy one separately.

## Disclaimer

This project is a **player client** only. It does not include, store or distribute any audio, video or playlist source. Users must supply their own lawful sources and are responsible for compliance with local law. The author is not responsible for any third-party content.

---

Other projects by the same author: [MingCha · Android app behaviour inspector](https://github.com/finebear-lang/mingcha)
