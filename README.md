<p align="center">
  <img src="images/logo.png" alt="Internet TV Neo Logo" width="220" />
</p>

# Internet TV Neo

**Internet TV Neo** is a retro-styled IPTV player for **Android TV** inspired by the original **InternetTV** (https://github.com/asabino2/internetTV) application created in the late 1990s and the iconic late-1990s DIRECTV satellite receiver On-Screen Display (OSD).

Built with **Kotlin**, **Jetpack Compose**, and **AndroidX Media3 (ExoPlayer)**, it brings the unmistakable 3D-beveled CRT set-top box aesthetic—translucent channel banner, expanded synopsis panel, classic navy/gold EPG grid, and D-pad-first remote navigation—to modern Android TV devices.

---

## Key Features

- **Multi-Playlist M3U / XMLTV Manager, Fixed Demo & Internal DVB/ISDB-T/ATSC Tuner**
  - Save, edit, delete (with confirmation dialog), and switch between multiple user M3U + XMLTV source pairs (with one active source loaded at a time).
  - Includes a built-in fixed **Demo Channels** playlist (use-only, non-editable, non-deletable) and, whenever a DVB-T/T2, DVB-S/S2, DVB-C, ISDB-T, or ATSC tuner is connected or built into the Android TV, a fixed **Internal Tuner** (`Sintonizador Interno`) playlist with a hardware device selector reading broadcast channels and EPG directly from the tuner.
  - Supports **HTTP/HTTPS URLs** (with optional **Username** and **Password** Basic authentication when URL mode is selected), **local files** (`.m3u` / `.m3u8` / `.xml` / `.xml.gz`), and automatic **Dummy XMLTV**.
  - Supports `#EXTINF` metadata (`tvg-id`, `tvg-name`, `tvg-logo`, `tvg-chno`, `group-title`) and `#EXTVLCOPT` (`http-user-agent`, `http-referrer`).
- **XMLTV Guide & Automatic Dummy XMLTV**
  - Load Electronic Program Guide data from an **HTTP/HTTPS URL** or **local file**, with automatic detection for both plain `.xml` and GZIP-compressed `.xml.gz` files.
  - If no XMLTV source is configured (or if a channel has no guide entries), the app automatically generates a **24-hour Dummy XMLTV** schedule so the channel banner, expanded info panel, and EPG grid always remain populated.
- **Late-1990s DIRECTV-Inspired Channel Banner & Info Panel**
  - Translucent steel-grey beveled OSD displaying channel logo (with bold callsign fallback), channel number, program title, start/end time, rating, active audio language, live clock, date, and category.
  - Expandable synopsis panel directly below the banner showing full program details.
- **Multi-Audio & Closed Caption / Subtitle Controls**
  - Live selection of available ExoPlayer audio tracks (with language and Stereo/Mono/5.1 labels).
  - Live selection of available subtitle tracks, including an explicit **Off (No subtitles)** option.
- **Classic 90s Electronic Program Guide (EPG)**
  - Full-screen beveled steel-grey & cobalt-blue grid with 30-minute time slots, top program preview header, golden-yellow focus highlight, live current-time marker line, and instant tuning on `OK`.
- **Receiver Settings**
  - Configure M3U and XMLTV sources (URL, local file, Demo, or Dummy XMLTV).
  - **Themes (`DIRECTV 90s`, `SKY UK 2000s`, `SKY Latin America 2003 (OpenTV)`)**: switch the complete visual theme of menus, OSD overlays, channel banner, dialogs, and Electronic Program Guide on the fly.
  - **Reload List**: immediately re-fetches/re-reads the active M3U and XMLTV sources to refresh channels and program guide data.
  - **App Language Selector**: switch the entire interface language on the fly.
- **Full Multi-Language Interface (13 Languages)**
  - Automatically defaults to the device's language when supported, falling back to **English** for any other system locale (with automatic RTL layout for Arabic).
  - Supported languages:
    - **Portuguese** (`Português`)
    - **English** (`English`)
    - **Spanish** (`Español`)
    - **French** (`Français`)
    - **Italian** (`Italiano`)
    - **German** (`Deutsch`)
    - **Polish** (`Polski`)
    - **Turkish** (`Türkçe`)
    - **Chinese** (`中文`)
    - **Russian** (`Русский`)
    - **Ukrainian** (`Українська`)
    - **Japanese** (`日本語`)
    - **Arabic** (`العربية`)

---

## Android TV Remote Control Mapping

| Remote Button | Action |
|---|---|
| **D-Pad Up / Down** (`CH+` / `CH-`) | Switch to the next / previous channel (works in fullscreen and while the banner is visible) |
| **Center / OK / Enter** | Show the top channel banner; execute the focused icon or dialog/EPG selection |
| **D-Pad Left / Right** | Move across the 7 banner action icons, scroll horizontally through EPG time slots, or navigate the Teletext control bar |
| **Back** | Collapse expanded program info, close dialogs/EPG/settings, or hide the channel banner |
| **Digits `0`–`9`** | Direct channel number tuning |
| **Guide** / **Info** / **Menu** | Direct shortcuts to EPG, expanded program info, and Settings |

### Banner Action Icons (Left to Right)

1. **Program Info** — Expands or collapses the full program description panel beneath the banner.
2. **Stream Statistics** — Opens the live technical stream statistics popup (URL, codecs, container, HD/SD/LQ quality, HDR/SDR dynamic range, real-time bitrate, transfer speed, audio tracks, subtitle tracks with charset, stream metadata, and Server info with HTTP banner & GeoIP location).
3. **Audio Language** — Opens the audio track selector popup (when multiple audio tracks exist).
4. **Subtitles (CC)** — Opens the subtitle selector popup (includes **Off / No subtitles**).
5. **Teletext** — Opens the full-screen DVB Teletext viewer when the active stream carries DVB Teletext (automatically disabled when the channel has no Teletext).
6. **EPG Guide** — Opens the full-screen late-1990s DIRECTV-style Electronic Program Guide.
7. **Settings** — Opens Receiver Settings (M3U source, XMLTV source, Reload List, Demo Channels, and App Language).

---

## Tech Stack & Project Structure

- **Platform**: Android TV (`minSdk 21`, `targetSdk 34`, `compileSdk 35`, Leanback Launcher enabled)
- **Language**: Kotlin 2.2
- **UI**: Jetpack Compose + custom 3D-beveled retro OSD components & Canvas icons
- **Playback**: AndroidX Media3 ExoPlayer (`HLS`, `DASH`, `RTSP`, `MPEG-TS`, `MP4` via OkHttpDataSource)
- **Persistence**: Jetpack DataStore Preferences
- **Image Loading**: Coil Compose

```text
app/src/main/java/com/retrotv/directiptv/
├── MainActivity.kt                  # Activity entry point, SAF pickers & D-pad key dispatch
├── data/
│   ├── ConfigRepository.kt          # DataStore persistence for M3U, XMLTV, channel & language
│   ├── ContentLoader.kt             # HTTP(S) OkHttp, SAF content:// and local file loader
│   ├── DummyXmltvGenerator.kt       # Automatic 24-hour Dummy XMLTV generator & fallback merger
│   ├── M3uParser.kt                 # M3U/M3U8 parser + built-in demo playlist
│   └── XmltvParser.kt               # Streaming SAX XMLTV parser with GZIP auto-detection
├── i18n/
│   ├── AppLanguage.kt               # 13 supported languages, RTL detection & device locale resolution
│   └── AppStrings.kt                # Complete localized string tables for all 13 languages
├── model/                           # Channel, Program, EpgData, TrackOption, SourceConfig
├── player/
│   └── IptvPlayerManager.kt         # Media3 ExoPlayer wrapper, TvView tuner state & track control
├── tuner/
│   └── DvbTunerRepository.kt        # Android TV TIF, USB DVB & Linux DVB tuner detection, channels & EPG loader
└── ui/
    ├── MainViewModel.kt             # App state machine, remote key handling, reload & EPG logic
    ├── MainScreen.kt                # Fullscreen PlayerView + OSD overlay orchestration
    ├── theme/
    │   ├── AppTheme.kt              # Selectable interface themes (DIRECTV 90s, SKY UK 2000s & SKY LA 2003)
    │   ├── RetroColors.kt           # Late-1990s DIRECTV palette & 3D bevel modifiers
    │   ├── SkyLaTheme.kt            # 2003 SKY Latin America (OpenTV) wave backdrop, rings & icon tiles
    │   └── SkyUkTheme.kt            # Early-2000s Sky Digital UK palette, cloud backdrop & orbital header/footer bars
    └── components/
        ├── ChannelBannerOverlay.kt  # Compact banner & expanded program info overlay
        ├── DirectvEpgOverlay.kt     # 90s DIRECTV-style EPG grid
        ├── RetroIcons.kt            # Custom Canvas retro OSD action icons
        ├── SettingsOverlay.kt       # Receiver settings (M3U, XMLTV, Demo, Reload, Language)
        ├── TimeFormatters.kt        # Locale-aware clock & DIRECTV date formatters
        └── TrackSelectorDialog.kt   # Retro beveled popup for Audio, Subtitles & Language
```

---

## Screenshots
<img width="3840" height="2160" alt="Internet TV 2 0_20261231_142520" src="https://github.com/user-attachments/assets/3aab8034-eb58-42a5-b1b9-f620177ed510" />

<img width="3840" height="2160" alt="Internet TV 2 0_20261231_142533" src="https://github.com/user-attachments/assets/2c1113c1-b49e-4fd9-9cb3-38da3a9513d6" />

<img width="1920" height="1080" alt="Internet TV 2 0_20261231_142603" src="https://github.com/user-attachments/assets/87b76d27-cad0-4e0e-8b7e-aeddd27d0f2f" />





## Building & Installing

### Prerequisites
- JDK 17 or 21 (Android Studio JBR works out of the box)
- Android SDK with API 35 installed (`local.properties` pointing to your SDK path)

### Run Unit Tests
```bash
./gradlew testDebugUnitTest
```

### Build Debug APK
```bash
./gradlew assembleDebug
```
The compiled APK will be output to:
```text
app/build/outputs/apk/debug/app-debug.apk
```

### Install on Android TV / Emulator
```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

---

## Changelog

### v1.6.0
- **Fixed "Demo Channels" Playlist**:
  - Removed the Demo Channels mode from the New / Edit Playlist editor (user-created playlists now focus exclusively on M3U URL and Local File sources).
  - Promoted **Demo Channels** to a permanent fixed playlist inside the Playlist Manager with only the **Use** action (cannot be edited or deleted).
- **Playlist Deletion Confirmation Popup**:
  - Deleting any user-created playlist now displays a themed confirmation dialog (`DIRECTV 90s`, `SKY UK 2000s`, and `SKY Latin America 2003`) asking the user to confirm before removing the list.
- **Fixed "Internal Tuner" (`Sintonizador Interno`) for DVB / ISDB-T / ATSC Hardware**:
  - Automatically detects built-in Android TV tuners (TV Input Framework / Tuner HAL), Linux DVB frontends (`/dev/dvb`), USB-connected DVB-T/T2, DVB-S/S2, DVB-C, ISDB-T, and ATSC dongles (with live USB attach/detach refresh), and the installed external **Driver DVB-T** app (`info.martinmarinov.dvbdriver` / `dtvdriver://`, the same user-space USB DVB-T/T2/C driver used by DVB Televizor).
  - When **Driver DVB-T** is selected, all physical tuner features (**Use**, **Tune** with country frequency tables, **Frequency List**, manual frequency add/edit/delete with immediate tuning, **Channels** per frequency, and live MPEG-TS TV playback via a local single-program PAT loopback bridge) operate through the external DVB-T Driver TCP control & transport stream sockets.
  - When tuner hardware is present, displays a fixed **Internal Tuner** (`Sintonizador Interno`) playlist in the Playlist Manager with **Use** and **Edit** actions only (cannot be deleted).
  - Opening **Edit** on **Internal Tuner** displays all connected tuner devices with 3 actions per device:
    - **Use**: selects and activates that tuner device immediately.
    - **Tune** (physical tuners): opens a **Country Selector** popup, downloads that country's broadcast frequency scan table from the Internet (LinuxTV `dtv-scan-tables` with ITU-R regional fallback), attempts real hardware RF tuning (Android 11+ Tuner HAL with PAT/SDT/NIT/VCT MPEG-TS PSI/SI parsing, Linux DVB, and deep Android TIF RF extraction, with native TV Setup fallback if OS restricts direct HAL access), saves locked frequencies, and adds detected channels.
    - **Frequency List**: displays saved/scanned RF frequencies with **Channels** (`Canais` — popup listing all channels on that frequency), **Edit**, **Delete** (with confirmation popup), and **Add Manually** (Frequency required; Symbol Rate & FEC optional — immediately tunes the newly added frequency upon saving to recover its channels). For **Virtual Tuners** (e.g. LiveTV app), displays the read-only list of channel names instead of RF frequencies (no Add, Edit, or Delete).
- **Internal Tuner Stream Statistics View**:
  - When playing from **Internal Tuner**, the Stream Statistics popup replaces the **Stream URL** row with RF tuning parameters: **Frequency**, **Symbol Rate**, **FEC**, **Virtual Channel** (shown when present), and **Real Channel**.
  - The **Server** section displays the local Android TV's own hardware & OS details (omitting **IP Address** and **ISP**) and adds a new **`DEVICE`** field showing the name and model of the active DVB tuner device.
  - Fully localized all new strings across all 13 supported languages.

### v1.5.1
- **New Theme: `SKY Latin America 2003 (OpenTV)`**:
  - Added a third selectable retro satellite receiver theme under **Settings → Themes**, inspired by the 2003 SKY Latin America (SKY Brasil / SKY México) OpenTV interface:
    - **Zapping / Channel Banner OSD**: floating top-right amber-gold channel number & name overlay paired with a deep cobalt-navy bottom OSD bar featuring the signature vertical `▲ / ◯ / ▼` amber-gold navigation column, ice-blue channel title, bold white program name, `◄ HH:mm - HH:mm ►` time strip, white circular rating badge, boxed live clock, `Sinopsis ⊕` golden circle badge, expandable synopsis panel above the banner, and compact white-bordered OpenTV action buttons.
    - **OpenTV Menus & Receiver Settings**: swirling sapphire-to-midnight blue wave backdrop, centered top dock of 6 rounded-square white-outlined icons, split two-panel menu layout with dark-navy white-framed golden focus bar (`◯` ring + `▼` indicator), framed right preview/status card, bottom `⊕` / `?` golden circular hints, and bottom-right brand watermark.
    - **EPG (`Guía de Programación`) & System Alerts**: deep cobalt-navy OpenTV EPG grid with white-framed golden focus highlight, clean centered deep-blue system message box for Tuning / No Signal alerts, plus themed Playlist Manager/Editor, Stream Statistics, Selector Popups, Radio Visualizer, Music Metadata overlay, and Teletext toolbar/keypad.
- **Japanese, Arabic & German Language Support (13 Languages Total)**:
  - Added full **Japanese** (`日本語`, `ja`), **Arabic** (`العربية`, `ar`), and **German** (`Deutsch`, `de`) translations across the entire interface (all menus, OSD, EPG, dialogs, Teletext, and Stream Statistics), with automatic device-locale detection and native **RTL (Right-to-Left)** layout direction support when Arabic is active.

### v1.5.0
- **Multi-Theme System (`Themes` Option in Receiver Settings)**:
  - Added a new **Themes** (`Temas`) option in Receiver Settings with live theme switching and persistent storage, starting with two retro satellite receiver themes:
    - **DIRECTV 90s** (default): the classic late-1990s DIRECTV steel-grey 3D-beveled OSD, top channel banner, and navy/gold EPG grid.
    - **SKY UK 2000s** (new): inspired by the iconic early-2000s Sky Digital UK OpenTV interface, featuring:
      - Bottom **Search & Scan** OSD channel banner with white channel/date header, vivid royal-blue `NOW` & upcoming (`NEXT`) program rows, white action bar with orange-gold diamond indicators, Sky-styled action pills with yellow focus highlight, and an expandable Sky Digital synopsis panel above the banner.
      - Full-screen **Sky Guide (`TV GUIDE LISTINGS`)** EPG with luminous sky-blue cloud gradient backdrop, white brand corner badge, azure orbital-arc header & footer bars, dark-navy time axis (`Today`, 30-min slots), deep royal-blue channel & program rows with bright Sky yellow focus highlight, 4-color RGBY interactive legend (`Page Up`, `Page Down`, `+24 Hours`, `-24 Hours`), and classic yellow `SELECT` prompt badge.
      - Sky Digital **Services** numbered menu layout for Receiver Settings and all selector popups (Audio, Subtitles, Language, Themes), plus themed Playlist Manager/Editor, Stream Statistics, Buffering / No Signal box, Numeric Channel Entry, Radio Visualizer, Music Metadata overlay, and Teletext toolbar/keypad.
  - Fully localized all new theme & Sky UK UI labels across all 10 supported languages.

### v1.0.1
- **Quality Field Enhancements (Framerate & Aspect Ratio)**:
  - Enhanced the **Quality** row in Stream Statistics to display resolution, live framerate (`fps`, with real-time frame measurement fallback when absent from container metadata), and display aspect ratio (e.g. `16:9`, `4:3`, `21:9`, accounting for anamorphic broadcast pixel aspect ratios).
- **Streamlined Server Section in Stream Statistics**:
  - Removed the separate **HTTP Server Banner** header block from the Stream Statistics popup for a cleaner layout.
  - Added **ISP** and **Content-Type** directly inside the **Server** section alongside Server Name, Operating System, IP Address, and Location.
- **Configurable Missing-EPG Display Mode**:
  - Added a per-playlist option inside the Create/Edit Playlist popup allowing the user to choose what is displayed as the program title and description when no EPG exists for a channel: **Dummy title & description** (default) or **Full channel name**.
- **Settings Focus & Read-Only Refinement**:
  - Made the main Receiver Settings screen read-only for M3U/XMLTV sources (editing is performed exclusively in the Playlist Manager / Editor popups) and improved Android TV D-pad focus isolation and restoration when opening/closing popups.

### v1.0.0
- **Multiple M3U / XMLTV Playlist Manager**:
  - Added a **Manage Playlists** button and modal dialog in Receiver Settings allowing users to **create**, **edit**, **delete**, and **select** between multiple saved M3U/XMLTV pairs (with one active M3U/XMLTV pair used at a time, and seamless automatic migration from earlier single-playlist settings).
  - Built a dedicated **Create / Edit Playlist** popup containing all M3U and XMLTV configuration options (M3U URL, local M3U file, Demo channels, XMLTV URL, local XMLTV file, and automatic Dummy XMLTV) plus a custom profile name.
- **Optional URL Username & Password Authentication**:
  - Added optional **Username** and **Password** fields inside the Create/Edit Playlist popup (and Receiver Settings) that appear **only when URL mode is selected** for M3U or XMLTV sources.
  - Automatically applies HTTP Basic authentication when downloading authenticated M3U/XMLTV URLs and when streaming channels hosted on the same authenticated M3U server.
  - Fully localized across all 10 supported languages.

### v0.1.1
- **Rebranding to Internet TV Neo**: Renamed the application to **Internet TV Neo** across launcher icons, Android TV Leanback banner, settings header, stats dialog, `README.md`, and all 10 localized languages, with the new `@TV INTERNET TV NEO` logo.
- **HDR / SDR Dynamic Range Indicator**: Added a dedicated **Dynamic Range (HDR/SDR)** row directly below the HD/SD/LQ quality indicator in the Stream Statistics popup, identifying `HDR` (`HDR10 / PQ`, `HLG`, `Dolby Vision`) vs `SDR` along with color space (`BT.2020`, `BT.709`, `BT.601`) and bit depth when reported by the stream.
- **Server & HTTP Banner Section in Stream Statistics**: Added a new **Server** group displaying the server name (e.g. `HTS/tvheadend`, `nginx`, `cloudflare`), inferred operating system, connected server IP address, geographic location (City, State, and Country for public IPs, or Local Network / LAN for private addresses), ISP/ASN when available, TLS version/cipher, and all captured HTTP response banner headers (`HTTP/1.1 200 OK`, `Server`, `Cache-Control`, `Connection`, `Content-Type`, `Content-Length`, `Via`, `X-Cache`, etc.).

### v0.1.0
- **Full DVB Teletext Support (ETSI EN 300 472 / ETS 300 706 Level 1.5)**:
  - Added a new **Teletext** icon button in the channel banner positioned between **Subtitles (CC)** and **EPG Guide**.
  - Automatically sniffs MPEG-TS PAT/PMT DVB Teletext descriptors (`0x56` / `0x46`) and EBU Teletext PES packets directly from the active ExoPlayer stream with no extra network connection; the button is automatically **enabled** when Teletext is detected and **disabled** when absent.
  - Built a full-screen 40×25 CRT Teletext viewer supporting 8-color text, contiguous and separated 2×3 mosaic block graphics, double-height characters, flashing text, national character sets (including Portuguese/Spanish, German, French, Italian, English, Swedish, Czech), Level 1.5 `X/26` diacritical accents (`ã`, `õ`, `ç`, `á`, `é`, `í`, `ó`, `ú`, etc.), `X/27/0` FLOF/Fastext Red/Green/Yellow/Blue links, Index (`100`), subpage cycling, **Hold**, **Reveal** (concealed text), **Mix** (transparent overlay over live video), **Zoom** (Normal / Top 2× / Bottom 2×), direct `0`–`9` page entry, and an on-screen D-pad keypad (`123`) for minimalist Android TV remotes.
  - Localized all Teletext UI labels across all 10 supported languages.

### v0.0.9
- **Stream Metadata Group in Statistics Popup**: Added a new **Metadata** section right after the subtitle tracks in the Stream Statistics dialog, displaying all non-audio/non-subtitle metadata detected in the active stream (including ID3 frames, ICY/Shoutcast headers & stream titles, Vorbis comments, MP4/MDTA tags, EMSG/SCTE-35 events, HLS track metadata, `MediaMetadata` fields, and `METADATA` stream tracks), fully localized across all 10 languages.

### v0.0.8
- **Live Stream Statistics Icon & Popup**: Added a dedicated **Stream Statistics** icon in the channel banner (positioned between **Program Info** and **Audio Language**) that opens a live-updating retro statistics dialog displaying:
  - Stream URL, video codec, container format, quality tier (`HD`, `SD`, or `LQ` with resolution & FPS), real-time stream bitrate, and live video transfer speed.
  - Active audio codec, audio bitrate, channel layout, sample rate, and whether multiple audio tracks are available (listing every audio track's name, codec, and language).
  - Subtitle track availability, listing every available subtitle track with its language, format, and charset.
- **Radio / Audio-Only Animated Screen**: When tuning to a radio or audio-only channel (without a video track), displays a retro late-90s DIRECTV Music/Radio screen with a smooth animated segmented LED spectrum equalizer and channel header.
- **Bottom-Left Music Metadata Overlay**: For MP3, Shoutcast/Icecast (`Icy-MetaData`), ID3, Vorbis, or other streams carrying track metadata, displays a translucent retro overlay in the bottom-left corner with the song title, artist/author, and album.

### v0.0.7
- **Embedded HLS Closed Captions (CEA-608 / CEA-708) Fix**: Configured HLS playback with `setAllowChunklessPreparation(false)` and `DefaultHlsExtractorFactory(..., exposeCea608WhenMissingDeclarations = true)` so streams carrying embedded MPEG-TS/H.264 SEI closed captions without manifest declarations (such as CBS News) properly expose selectable subtitle tracks (`CC1 (CEA-608)`, etc.) instead of showing only the **Off** option.

### v0.0.6
- **Automatic Signal Recovery (No Signal Auto-Reconnect)**: While a channel is showing the **NO SIGNAL** alert, the player continuously checks in the background every 5 seconds to see if the stream comes back online.
  - When the stream recovers, the **NO SIGNAL** alert automatically disappears and playback resumes seamlessly.
  - Background checking continues without flickering the OSD until either the signal returns or the user switches to another channel.
  - Added localized automatic signal recovery status note across all 10 supported languages.

### v0.0.5
- **Detailed "NO SIGNAL" OSD Box**: When tuning fails due to a stream error, offline server, ended broadcast, or 15-second buffering timeout, the **TUNING CHANNEL** box switches to a red alert header, displays **NO SIGNAL**, and shows the specific error reason directly underneath (localized in all 10 languages).
- **Improved Playback Responsiveness**: Tuned playback HTTP connect/read timeouts and retry policy so offline channels report **NO SIGNAL** promptly instead of hanging indefinitely.
- **UI Polish**: Fixed the tuning box header bar to span the full width of the OSD dialog and displayed the app version badge in Receiver Settings.

### v0.0.4
- **Broad Android TV Installation Compatibility**: Lowered `minSdk` to `21` (Android 5.0+), enabled APK signing schemes `v1 + v2 + v3`, enabled legacy native library packaging (`extractNativeLibs=true`), added base-density TV banner fallback, and provided signed release builds to prevent package parsing errors on Android TV devices.

### v0.0.3
- **Rebranding to Internet TV 2.0**: Updated app name, adaptive launcher icons, Android TV Leanback banner, and in-app branding with the `@TV INTERNET TV 2.0` logo.
- **Reload List & 10-Language Localization**: Added **Reload List** and **Language** buttons to Receiver Settings with full live localization across Portuguese, English, Spanish, French, Italian, Polish, Turkish, Chinese, Russian, and Ukrainian (auto-detecting device locale with English fallback).
- **Documentation**: Added full English `README.md`.

### v0.0.1
- Initial release with late-1990s DIRECTV-inspired OSD banner, expanded program info panel, audio & subtitle track selectors, classic EPG grid, M3U/XMLTV (URL & local file) support, automatic 24-hour Dummy XMLTV, and Android TV D-pad remote controls.

