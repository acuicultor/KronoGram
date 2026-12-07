<p align="center">
  <img src="docs/kronogram_banner.jpg" alt="KronoGram Banner" width="760" />
</p>

<h1 align="center">KronoGram</h1>

<p align="center">
  <strong>A more private, customizable, and comfortable Telegram client for Android</strong>
</p>

<p align="center">
  <a href="README.md">🇪🇸 Español</a> &nbsp;·&nbsp; <strong>🇬🇧 English</strong>
</p>

<p align="center">
  <a href="https://github.com/acuicultor/KronoGram/releases/latest">
    <img src="https://img.shields.io/badge/Download_Latest_Version_(APK)-GitHub_Releases-00B4D8?style=for-the-badge&logo=android&logoColor=white" alt="Download Latest Version (APK)" height="46" />
  </a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%207.0%2B-00E5FF?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Version-1.0.2%20%C2%B7%20TG%2013.2.2-0284C7?style=for-the-badge" alt="Version 1.0.2 · TG 13.2.2" />
  <a href="https://t.me/KronoGramSupport">
    <img src="https://img.shields.io/badge/Telegram%20Support-%40KronoGramSupport-26A5E4?style=for-the-badge&logo=telegram&logoColor=white" alt="Telegram Support Group" />
  </a>
  <img src="https://img.shields.io/badge/Google%20Play-Coming%20Soon-1E293B?style=for-the-badge&logo=google-play&logoColor=00E5FF" alt="Coming Soon on Google Play" />
  <img src="https://img.shields.io/badge/License-GPLv2-0F172A?style=for-the-badge" alt="GPLv2 License" />
</p>

---

## What is KronoGram?

**KronoGram** is an Android messaging client built on the official **Telegram** source code. It preserves all the speed, stability, and compatibility of Telegram while adding a comprehensive suite of features designed for **advanced privacy, a locked hidden vault, a Liquid Glass visual engine, an integrated Theme Studio, a BYOK AI assistant, offline voice transcription, portable cloud backups, and everyday productivity**.

---

## Screenshots

<table align="center">
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/01_chat_list_liquid_glass.png" alt="Chat list with icon folder tabs and Liquid Glass" width="195" /><br />
      <sub><strong>Chat List &amp; Liquid Glass</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/02_kronogram_settings.png" alt="KronoGram Settings and built-in updater" width="195" /><br />
      <sub><strong>KronoGram Settings</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/03_appearance_liquid_glass.png" alt="Liquid Glass engine and Dynamic Monet Accent" width="195" /><br />
      <sub><strong>Liquid Glass &amp; Monet</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/04_ai_assistant_summary.png" alt="In-chat AI Assistant summarizing unread messages" width="195" /><br />
      <sub><strong>In-Chat AI Assistant</strong></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/05_theme_studio.png" alt="Theme Studio with live preview and HEX keys" width="195" /><br />
      <sub><strong>Theme Studio</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/06_theme_studio_menu.png" alt="Theme Editor advanced tools and floating editor" width="195" /><br />
      <sub><strong>Floating Editor &amp; .attheme</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/07_privacy_zero_telemetry.png" alt="Zero Telemetry and tracker blocking" width="195" /><br />
      <sub><strong>Zero Telemetry</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/08_hidden_vault.png" alt="Locked Hidden Vault for chats and folders" width="195" /><br />
      <sub><strong>Hidden Vault</strong></sub>
    </td>
  </tr>
</table>

---

## Table of Contents

- [Screenshots](#screenshots)
- [Privacy, Ghost Mode & Hidden Vault](#privacy-ghost-mode--hidden-vault)
- [Zero Telemetry, Ad-Free & Privacy-Friendly Maps](#zero-telemetry-ad-free--privacy-friendly-maps)
- [Design, Appearance & Customization](#design-appearance--customization)
- [Chats, Folders, Gestures & Storage](#chats-folders-gestures--storage)
- [AI Assistant, Offline Voice Transcription & Free Translation](#ai-assistant-offline-voice-transcription--free-translation)
- [Cloud & Local Backup](#cloud--local-backup)
- [Reliable Notifications & Push Diagnostics](#reliable-notifications--push-diagnostics)
- [Building from Source](#building-from-source)
- [Support & Community](#support--community)
- [Credits & Acknowledgements](#credits--acknowledgements)
- [License](#license)

---

## Key Features

### Privacy, Ghost Mode & Hidden Vault

- **Full Ghost Mode:** Toggle everything in one tap (automatically saving and restoring your individual preferences when turned off) or configure each option independently:
  - **Don't mark messages as read** (with local read tracking, skipping open confirmation on view-once media, and a manual **"Mark as read"** action inside the chat `⋮` menu without turning off global Ghost Mode).
  - **Don't mark stories as viewed.**
  - **Hide "typing..." status.**
  - **Hide "online" status.**
- **Hidden Chats & Folders Vault:**
  - Hide individual chats (via long-press or multi-select) and entire folders (by long-pressing a folder tab).
  - **Discreet quick access:** Long-press the **"KronoGram"** title in the top chat bar or open it from *KronoGram Settings*.
  - **Multi-layer protection, cryptographic hardening & strict re-authentication:** Lock the vault with **Biometrics** (fingerprint/face), a **Numeric PIN** (4–8 digits), a **Custom Password**, or **Biometrics + PIN/Password**, stored using **PBKDF2-HMAC-SHA256 (100,000 iterations with random salt and automatic migration from legacy hashes)**, with **progressive anti-brute-force lockout cooldowns**, **fail-closed biometric handling** when biometrics become unavailable without a fallback, and mandatory re-authentication whenever opening the vault or modifying its lock configuration.
  - **Full support for Forums (topic groups/channels), Direct Messages (monoforums) & Communities:** Opening a forum from the vault opens its topics/folders list directly with unread counters (or topic tabs when enabled), alongside native routing for channel direct messages, communities, Saved Messages, and a quick **"View as topics"** action in the long-press menu.
  - **Comprehensive screenshot protection (`FLAG_SECURE`) & auto-lock:** Automatically blocks screenshots, hides previews in Recents, and enforces re-authentication upon returning from the background across the vault, hidden chats, **hidden forum topic lists**, **hidden communities**, and **sensitive AI Assistant sheets**, while also clearing sensitive clipboard/cache state on lock.
  - **Full control & Android 15/16 hardening:** Mute notifications and previews for hidden chats/folders, hide chats belonging to hidden folders everywhere (including "All Chats" and search), auto-lock the vault when moving the app to the background, isolate internal services (`exported="false"`), and provide native 16 KB memory page alignment on `arm64-v8a`.
- **Anti-delete messages:** Preserves messages deleted by others locally on your device with a "deleted" indicator, with an option to exclude channels (enabled by default).
- **Local Edit History:** Automatically stores previous versions of edited messages in an isolated local SQLite database, viewable from the message context menu *(disabled by default)*.
- **Unlimited View-Once media:** Reopen self-destructing photos, videos, voice messages, and video messages as many times as you want, plus an optional toggle to allow screenshots and saving to your gallery.
- **Bypass restricted content:** Allows screenshots, screen recording, copying text, saving files, and forwarding in restricted channels, chats, stories, and secret chats.
- **On-screen discretion & extra controls:**
  - Hide your phone number in Settings, Navigation Drawer, and Profile.
  - Hide chat names and avatars in the main chat list for extra privacy in public.
  - Block starting or accepting Secret Chats.
  - **Confirm before calling:** Prompts for confirmation before starting 1-on-1 voice or video calls to prevent accidental taps *(disabled by default)*.

---

### Zero Telemetry, Ad-Free & Privacy-Friendly Maps

- **One-tap *Zero Telemetry* quick action (*Enable all / Disable all*)** with 100% independent per-option toggles:
  - **Block internal Telegram telemetry:** Stops `appLog`, device stats, and install referrer reporting.
  - **Disable Firebase Analytics:** Disables analytics and ad ID collection at runtime.
  - **Block ads & sponsored metrics:** Hides sponsored messages and videos in channels and prevents impression/click tracking.
  - **Strip URL trackers:** Automatically removes tracking query parameters (`utm_*`, `fbclid`, `gclid`, `igshid`, `si`, etc.) before opening links.
  - **Disable Google Push (FCM):** Opt out of Firebase Cloud Messaging and rely on Telegram's own background notification service.
- **Built-in OpenStreetMap provider:** Native map view powered by OpenStreetMap tiles (`tile.openstreetmap.org`) with dark-mode styling, markers, and location sharing without requiring a Google Maps API key.

---

### Design, Appearance & Customization

- **Liquid Glass & Frosted Glass Visual Engine (`GlassEngine`):**
  - **Three selectable modes:** **Liquid Glass** (real-time refraction and specular highlights on Android 13+, with an optimized specular mode on earlier versions), **Frosted Glass** (classic translucent frosted blur), or **Off** for maximum battery life and performance.
  - **Per-component granular toggles:** Independently enable or disable glass effects on the **Settings bar**, **Search bars**, **Bottom bar**, and **Chat bars**, automatically synchronized with Telegram's power-saving (`LiteMode`) flags.
- **KronoGram Theme Studio (Built-in Full-Screen & Floating Live Theme Editor):**
  - Accessible directly from *KronoGram Settings → Appearance → Theme Editor*, with **safe built-in theme cloning** so factory themes are never overwritten.
  - **860+ color keys with natural descriptions across 16 locales** (2-line wrapped labels without clipping, `#HEX` badges, and a toggle to show or hide technical key names).
  - **Full-Screen Theme Studio:** Live mini-preview card, category filters (*All*, *Modified*, *Top Bar*, *Chat List*, *Bubbles*, *Windows*, *Dialogs*, etc.), and instant search.
  - **Advanced Color Picker:** HSV color wheel, brightness and opacity sliders, direct **HEX & RGBA** input, one-tap **Copy / Paste HEX**, real-time **WCAG contrast badge**, **theme color palette**, and **recent colors**, paired with an explicit confirmation bar (*Cancel / Apply*).
  - **Power editing tools:** **Undo / Redo** (up to 50 single or batch steps), **Accent Palette harmonizer**, direct **Auto Monet Accent** toggle, **Find & Replace color** (exact or similar), wallpaper picker, and full `.attheme` management (**import, export, duplicate, rename, reset, and delete**).
  - **Floating Live Editor:** Minimizable floating bubble to tweak and preview colors live over any real screen in the app.
- **Live-Refreshing Monet (Material You) Themes & Dynamic Monet Accent:**
  - Choose between *Monet Light*, *Monet Dark*, and *Monet AMOLED* (pure black for OLED displays). On Android 12+, they detect system wallpaper or accent changes and refresh their palette live **without closing KronoGram from Recents**, with a harmonious slate-blue fallback on earlier Android versions and avatar color harmonization.
  - **Dynamic Monet Accent for any theme:** Enable the toggle in *KronoGram Settings → Appearance* (or inside the *Theme Studio* menu) to dynamically apply and auto-update the system Material You accent over **any built-in or user-created/imported theme**, non-destructively (without overwriting your `.attheme` file).
- **Three Visual Interface Styles:** Instantly switch the overall UI look between:
  - **Material You (Material 3 / Monet):** Modern rounded cards and Material 3 switches.
  - **iOS Style:** Centered headers, pills, and Cupertino-inspired toggles.
  - **Classic Style:** Clean, flat, borderless lists.
- **Direct "Browse Themes" shortcut:** Tapping *Themes* in *KronoGram Settings → Appearance* opens the *Browse Themes* gallery directly so you can pick or create themes immediately.
- **Hide the "Contacts" tab in the bottom bar:** Hide the Contacts navigation tab from *KronoGram Settings → Appearance* or by long-pressing the Contacts tab directly for a cleaner bottom bar.
- **Hide Stories & Show ID / Datacenter (DC):** Hide the Stories bar in the chat list and display numeric IDs and datacenter (DC) numbers on user, group, and channel profiles with one-tap ID copy *(disabled by default)*.
- **Smooth Splash Animation:** Toggle the smooth startup launch animation directly from Appearance settings.
- **Disable title marquee:** Stops continuous horizontal scrolling on long titles in headers and the media viewer.
- **Custom Adaptive KronoGram Icons:** Choose from multiple exclusive app icons (*Default*, *Vintage*, *Aqua*, *Premium*, *Turbo*, and *Nox*) with full adaptive and monochrome themed icon support.
- **Full 16-Locale Localization:** KronoGram Settings, Hidden Vault, Backup, Persistent Service, Theme Editor, secondary dialogs, and toast messages 100% natively translated across **English, Spanish, Russian, Chinese (Simplified & Traditional), Italian, French, Portuguese (and Brazilian Portuguese), German, Arabic, Ukrainian, Turkish, Korean, Japanese, and Dutch**.

---

### Chats, Folders, Gestures & Storage

- **Fully customizable folder tabs:**
  - **Display mode:** *Text only*, *Icon & text*, or *Icon only* (with a built-in custom folder icon picker).
  - **Five indicator styles:** *Default*, *Rounded*, *Pill*, *Bottom underline (VKUI)*, or *Text only (no indicator)*.
  - Subtle active-tab stroke outline, option to hide unread counters on tabs, and option to display the active folder name in the top header.
  - **Infinite folder scroll:** Loops smoothly between the first and last folder instead of jumping to Contacts (or disable horizontal swipe between folders altogether).
  - **Local "Favorites" (⭐) folder** and an option to hide the "All Chats" tab whenever custom folders exist.
  - **Sort unread chats first:** Automatically floats chats with unread messages to the top of the list (*Off*, *All unread*, or *Unmuted only*), with configurable scope (*Custom folders only* or *"All Chats" & folders*).
  - **Persistent custom folder order & optional sync diagnostics:** Preserves your manual folder ordering across Telegram server syncs, plus optional folder sync diagnostics (manual log export to Saved Messages and an auto-send switch disabled by default).
  - Quickly add or remove chats from any folder by long-pressing a chat in the list.
- **Chat gestures & productivity enhancements:**
  - **Customizable message swipe action:** *Reply*, *Edit (if own) / Reply*, *Save to Saved Messages*, *Translate*, *Forward*, *Copy text*, or *Disabled*.
  - **Customizable message double-tap action:** Choose between *Quick reaction* (default, with a **custom emoji picker**), *Reply*, *Copy text*, *Forward*, *Save to Saved Messages*, *Translate*, *Edit (if own)*, or *Disabled*.
  - **Anti-accident send confirmations:** Optional confirmation prompts before sending stickers/GIFs or voice and video messages *(disabled by default)*.
  - **Swipe to edit own messages:** Swipe left on your own sent messages to edit them immediately.
  - **Check "Delete for everyone" by default** when deleting messages.
  - **Exact timestamps with seconds** on message bubbles.
  - **Unlimited local pinned chats.**
  - **Message details, copy photo & go to first message:** Inspect technical message metadata (ID, dialog, exact timestamp, DC, file info), copy photos straight to the clipboard from the message context menu, and jump to the start of any chat with **"Go to first message"** in the `⋮` menu.
  - **Quick "Go to message" button in search** for files, links, and audio results.
  - **Context menu on long-press in search & shared media** for instant *Go to message*, *Select*, and *Forward* actions.
  - **Disable pull-to-next-channel / topic** when scrolling to the bottom.
  - **Spoiler Word Filter:** Automatically masks custom comma- or newline-separated words under Telegram spoilers (great for avoiding TV, movie, or sports spoilers).
- **Files, downloads & media player:**
  - **Download Speed Boost without Premium (Off / Fast / Extreme):** Unlocks larger 512 KB chunks, up to 8 parallel connections, and higher download concurrency without requiring a Telegram Premium subscription (available in *Chats & Folders → Storage & Files*).
  - **Enhanced video playback speed controls:** Quick `1x` speed pill button in the player bar (tap to open the speed selector, long-press to toggle `1x ↔ 2x`), a *Speed* shortcut inside the `⋮` overflow menu, compact one-tap presets (`0.5x / 1x / 1.5x / 2x`) kept visible on multi-quality HLS videos, and a unified long-press speed gesture across all videos (including videos longer than 3 minutes, Instant View, inline bots, and local videos).
  - **Practical audio & video controls:** Independent toggles to disable next voice/video-message autoplay, disable the proximity sensor during voice playback, and pause videos automatically when moving to the background (while respecting Picture-in-Picture) *(all disabled by default)*.
  - **Keep original filenames:** Saves documents with their original name instead of adding numeric prefixes.
  - **Per-message & per-album cache deletion:** Remove cached media for a specific message or album directly from the message context menu or media viewer, showing the exact space freed.
  - **One-tap cache cleaner:** Displays current cache size and clears temporary files without touching chats or your Downloads folder, plus a shortcut to Telegram's advanced Storage Usage manager.
- **Built-in GitHub Releases Updater:** Check for new releases manually from *KronoGram Settings* (with changelog notes, cancellable progress, **cryptographic SHA-256 verification** of downloaded APKs when published in the release, incomplete-download detection, and automatic ABI selection for `arm64-v8a`, `armeabi-v7a`, or `universal` APKs) or enable optional automatic checks every 24h *(disabled by default and always respecting Zero Telemetry)*.
- **Settings Search integration:** Every KronoGram setting can be found directly through Telegram's built-in Settings search bar.

---

### AI Assistant, Offline Voice Transcription & Free Translation

- **Built-in AI Assistant (Free with your own API key — No Telegram Premium):**
  - **OpenAI-compatible providers & curated active models:** **Groq**, **Google Gemini** (defaulting to **Gemini 3.5 Flash-Lite**), **OpenRouter (`:free`)**, **Mistral AI**, and **Custom (OpenAI-compatible API endpoint)** (enforcing HTTPS for remote servers).
  - **Live model discovery & connection tester:** Fetch available models directly from `/models` (automatically filtering non-chat models and prioritizing curated active models), enter a custom model ID, or test connectivity and latency in one tap.
  - **Seamless in-chat integration with live streaming & Markdown formatting:**
    - **Smooth results sheet with rich Markdown rendering** (headings, lists, bold, italics, and inline code) and native nested scrolling that prevents accidental sheet dismissal while scrolling.
    - **Dedicated AI button in the top chat bar** (plus entries inside the chat profile menu) to **summarize conversations**, **compose or improve messages**, or jump straight to AI settings.
    - **Single-message and multi-select context actions:** Summarize, explain, proofread, translate, or draft replies directly from the message menu with live streaming output.
  - **Customization & privacy by design:** Configure response language, summary message limit (`20 / 50 / 100` or **All unread — unlimited**, with paginated pending-history fetching, quick confirmation above 500 unread messages, and **automatic chunked summarization** for long conversations), response style/temperature (*Precise*, *Balanced*, *Creative*), and a **custom prompt manager**. Includes **automatic blocking in Secret Chats and the Hidden Vault**, **`FLAG_SECURE`** protection on sensitive sheets, **optional sender name anonymization**, and **on-device API key encryption via Android Keystore (AES-256-GCM)** with transparent migration.
- **Free Voice & Video-Message Transcription (No Premium, No API keys):**
  - Powered by **Vosk** and **Media3 FFmpeg/AudioDecoder**, running 100% offline on-device on any Android version, with *Zip-Slip* path validation when extracting voice models.
  - **Two modes:** *Automatic (Free Telegram → Local offline)* or *Always local offline (no servers)*.
  - **Built-in offline model manager (~31–48 MB per language):** Download or clear lightweight models for **8 languages** (*Spanish*, *English (US)*, *Portuguese*, *French*, *German*, *Italian*, *Russian*, and *Catalan*), plus automatic detection based on your app or system language.
- **Free Message & Full-Chat Translation:**
  - Unlock message, full-chat, and channel translation without Telegram Premium.
  - **4 selectable translation engines:** **Google Translate**, **Yandex Translate**, **Lingva Translate**, and official **Telegram**.

---

### Cloud & Local Backup

- **Telegram CloudStorage Backup (`@KronoGramCloudBot`):** Stores your settings in Telegram's native `CloudStorage` over MTProto (using chunked GZIP + Base64 encoding), with no third-party servers or hardcoded tokens.
- **Four sync modes:** *Automatic (on settings change, with 20-second smart debounce and offline retry)*, *Daily*, *Weekly*, and *Manual*.
- **Granular category selection (for both backup and restore):** Choose exactly what to include:
  - **KronoGram settings:** Includes custom folder icons & ordering, unread-first chat sorting, Liquid/Frosted Glass mode & per-bar toggles, **Dynamic Monet Accent**, Smooth Splash Animation, Theme Editor preferences (recent colors & technical keys toggle), AI Assistant settings & custom prompts (excluding API keys), and multi-account entries.
  - **Main Telegram settings** (including multi-account support).
  - **Theme, appearance & portable custom `.attheme` themes:** Backs up day/night theme settings together with the color palettes of custom `.attheme` themes created or edited in the Theme Editor, automatically remapping file paths when restoring on a fresh install or another device.
  - **Telegram notifications.**
  - **Hidden Vault list** *(unchecked by default for privacy)*.
- **Pre-apply SHA-256 validation, path-traversal protection & atomic rollback:** Verifies cryptographic **SHA-256** backup integrity and sanitizes `.attheme` paths/filenames before writing to disk, automatically rolling back both preferences and themes if any error occurs during restore.
- **Saved Messages & local `.kronogram` files:** Send backups directly to *Saved Messages* — tap any `.kronogram` file in a chat to restore immediately — or export/import locally via Android's Storage Access Framework (SAF).
- **Private & secure by design:** Never exports active login sessions, app passcodes, tokens, AI Assistant API keys, screen-dependent overlay coordinates, or your Hidden Vault PIN/password.
- **Safe defaults reset:** Reset only KronoGram settings (including Theme Editor preferences and Glass defaults) with an option to keep your Hidden Vault untouched.

---

### Reliable Notifications & Push Diagnostics

- **Persistent Foreground Service (OEM anti-kill):** Optional low-priority silent notification designed for devices with aggressive battery management (Xiaomi/HyperOS, Samsung, Huawei, Oppo…) so messages arrive reliably with the screen off.
- **Background MTProto TCP Connection:** Keeps push delivery active when Google Push (FCM) fails or is disabled.
- **Built-in Push Diagnostics Center:** Inspect Google Play Services, FCM status, FCM token and registration (with full technical details and quick copy), notification permission, battery optimization status (with direct shortcuts to system settings), anti-kill service status, and last received FCM push; also lets you **force FCM token re-registration** and trigger a **local test notification** in one tap.
- **Android Auto support:** Read and reply to messages from your car display via `MessagingStyle` notifications and the native Android Auto messaging app (`CarAppService`), play voice notes, and browse music from your chats while respecting app passcode lock and KronoGram's Hidden Vault.

---

## Building from Source

For security reasons, this repository **does not include** real Telegram API credentials (`API_ID` / `API_HASH`), `google-services.json`, or signing keystores (`.jks` / `.keystore`). All sensitive files are ignored in `.gitignore`, and sanitized `.example` templates are provided so you can build with your own keys.

### Requirements
- **JDK:** Java 21
- **Android SDK:** API Level 36 (`compileSdk 36`, `targetSdk 36`, `minSdk 24`, `buildTools 36.0.0`)
- **Gradle:** 9.3.1 (bundled via `./gradlew`) · Android Gradle Plugin `9.1.1`
- **Application ID:** `com.rcuenca.kronogram` *(if you build or distribute your own fork with Firebase, you may change `applicationId` in `app/build.gradle`)*

### 1. Configure Telegram API Credentials (`API_ID` & `API_HASH`) *(required to sign in)*

Every custom Telegram client build needs its own developer credentials:

1. Visit [my.telegram.org](https://my.telegram.org) and sign in with your Telegram account.
2. Open **API development tools**, create an application, and copy your **`App api_id`** (integer) and **`App api_hash`** (hex string).
3. Supply your credentials using **either** method:
   - **Option A — Local `secrets.properties` file (recommended for local development):**
     Copy the root template file:
     ```bash
     cp secrets.properties.example secrets.properties
     ```
     Edit `secrets.properties` *(ignored by Git)* with your values:
     ```properties
     TELEGRAM_API_ID=12345678
     TELEGRAM_API_HASH=0123456789abcdef0123456789abcdef
     ```
   - **Option B — Environment variables (ideal for CI/CD / GitHub Actions):**
     Export `TELEGRAM_API_ID` and `TELEGRAM_API_HASH` before running Gradle. Environment variables take precedence over `secrets.properties`.

*(If you build without setting these credentials, Gradle prints a warning and falls back to empty placeholder values; the APK will still compile for UI inspection, but Telegram will reject login until valid credentials are supplied).*

### 2. Configure Firebase / `google-services.json` *(optional to build, recommended for FCM Push)*

The `com.google.gms.google-services` plugin in `app/build.gradle` is applied **conditionally**:

- **Without `app/google-services.json`:** The project **builds and runs cleanly**, falling back to Telegram's built-in background MTProto push connection (*KronoGram Settings → Notifications*).
- **With Firebase Cloud Messaging (FCM):**
  1. Create a project in the [Firebase Console](https://console.firebase.google.com/), register an Android app with package name `com.rcuenca.kronogram` *(or your custom `applicationId`)*, and add your signing certificate's SHA-1 fingerprint.
  2. Download `google-services.json` and place it at `app/google-services.json` *(see `app/google-services.json.example` for reference)*.
  3. **Security best practice:** In *Google Cloud Console → APIs & Services → Credentials*, restrict your Firebase Android API key to your package name and your Debug/Release SHA-1 certificate fingerprints.

### 3. Development Build (Debug)
Automatically builds all **3 installable APKs** signed with the debug keystore (`arm64-v8a`, `armeabi-v7a`, and a 2-ABI `universal` APK containing both ARM architectures while excluding `x86`/`x86_64`/`mips`):

```bash
./gradlew assembleDebug
```

*(Optional: pass `-Pabi=arm64-v8a`, `-Pabi=armeabi-v7a`, or `-Pabi=universal` to build a single target quickly during local development).*

Output files in `app/build/outputs/apk/debug/`:
- `KronoGram-<kronoVersion>-TG-<tgVersion>-arm64-v8a.apk`
- `KronoGram-<kronoVersion>-TG-<tgVersion>-armeabi-v7a.apk`
- `KronoGram-<kronoVersion>-TG-<tgVersion>-universal.apk` *(strictly `arm64-v8a` + `armeabi-v7a`)*

### 4. Production Build (Release APK & AAB)
Build all 3 release APKs (`arm64-v8a`, `armeabi-v7a`, and 2-ABI `universal`) signed with your own `.jks` or `.keystore` using environment variables:

```bash
KEYSTORE_PATH="/absolute/path/to/your-keystore.jks" \
STORE_PASSWORD="your_store_password" \
KEY_ALIAS="your_key_alias" \
KEY_PASSWORD="your_key_password" \
./gradlew assembleRelease
```

To generate a **Google Play Store-compliant** Android App Bundle (`.aab`) using the dedicated **`play`** build type (which strips `REQUEST_INSTALL_PACKAGES`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, the GitHub APK self-updater, and Play-restricted toggles, with `arm64-v8a` + `armeabi-v7a` and uncompressed `.so` alignment for 16 KB page support):

```bash
KEYSTORE_PATH="/absolute/path/to/your-keystore.jks" \
STORE_PASSWORD="your_store_password" \
KEY_ALIAS="your_key_alias" \
KEY_PASSWORD="your_key_password" \
./gradlew bundlePlay
```

Generated artifacts can be found in:
- **APK (GitHub / direct):** `app/build/outputs/apk/release/`
- **AAB (Google Play Store):** `app/build/outputs/bundle/play/`

*(If `KEY_ALIAS` is omitted while `KEYSTORE_PATH` is set, it defaults to `"upload"`. Running `assembleRelease` without `KEYSTORE_PATH` falls back to the bundled `debug.keystore`. For CI/CD pipelines such as GitHub Actions, store `TELEGRAM_API_ID`, `TELEGRAM_API_HASH`, a Base64-encoded `google-services.json`, and your keystore secrets in Repository Secrets).*

---

## Support & Community

Have questions, feedback, or bug reports? Join our official community or open an issue on GitHub:

- **Official Telegram Support Group:** [@KronoGramSupport](https://t.me/KronoGramSupport)
- **Bug Reports & Feature Requests:** [GitHub Issues](https://github.com/acuicultor/KronoGram/issues)
- **Downloads & Changelogs:** [GitHub Releases](https://github.com/acuicultor/KronoGram/releases)

---

## Credits & Acknowledgements

**KronoGram** wouldn't be possible without the vibrant open-source Telegram Android community. Special thanks to the following base projects, forks, and open-source libraries for their codebase, architecture, or feature and design inspiration:

### Official Base
- **[Telegram for Android](https://github.com/DrKLO/Telegram)** — Official open-source client on which KronoGram is built.

### Telegram Forks (Code, Architecture & Inspiration)
- **[Nekogram](https://github.com/Nekogram/Nekogram)** — Modular project foundation (Gradle setup, Media3, and LaTeX rendering), as well as inspiration for alternative translation providers and privacy/usability enhancements.
- **[AyuGram](https://github.com/AyuGram/AyuGram4A)** — Core inspiration for Ghost Mode, Anti-Delete message preservation, unlimited View-Once media, and restricted content bypass.
- **[exteraGram](https://github.com/exteraSquad/exteraGram)** — Inspiration for Monet (Material You) dynamic themes, folder tab indicator styles (rounded, pill, VKUI underline, icons), and modern UI refinements.
- **[Cherrygram](https://github.com/arsLan4k1390/Cherrygram)** — Inspiration for chat swipe gestures, folder customization, and search/media quality-of-life improvements.
- **[OctoGram](https://github.com/OctoGramApp/OctoGram)** — Inspiration for visual styles, settings organization, and backup/export concepts.
- **[OwlGram](https://github.com/OwlGramDev/OwlGram)** — Inspiration for Monet theming and UI/tab styling ideas.
- **[NekoX](https://github.com/NekoX-Dev/NekoX)** — Inspiration for advanced privacy controls, anti-telemetry toggles, and power-user options.
- **[Telegram FOSS](https://github.com/Telegram-FOSS-Team/Telegram-FOSS)** — Inspiration for privacy-first practices, optional non-FCM push operation, and replacing Google Maps with OpenStreetMap.
- **[Forkgram](https://github.com/Forkgram/TelegramAndroid)** — Inspiration for clean, practical everyday chat and file improvements.

### Open-Source Libraries & Services
- **[Vosk (Alpha Cephei)](https://alphacephei.com/vosk/)** — On-device offline speech recognition engine powering free voice transcription without servers.
- **[AndroidX Media3](https://github.com/androidx/media)** — Audio decoding and media playback pipeline.
- **[OpenStreetMap](https://www.openstreetmap.org/)** — Free, open map tiles powering KronoGram's built-in privacy-friendly map provider.
- **[Lingva Translate](https://github.com/thedaviddelta/lingva-translate)** — Open-source privacy-respecting translation frontend.
- **[JLaTeXMath](https://github.com/opencollab/jlatexmath) & [Markwon](https://github.com/noties/Markwon)** — Mathematical formula and rich text rendering support.

---

## Privacy Policy

Read our full Privacy Policy in [PRIVACY_POLICY.en.md](PRIVACY_POLICY.en.md) ([Español](PRIVACY_POLICY.md)) or the web version (`docs/privacy-policy.html` / [GitHub Pages](https://acuicultor.github.io/KronoGram/privacy-policy.html?lang=en)).

---

## License

**KronoGram** is free software released under the **GNU General Public License v2.0 (GPLv2)**, in compliance with the official Telegram for Android source code. See [LICENSE](LICENSE) for full details.
