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
  <img src="https://img.shields.io/badge/Version-1.2.2%20%C2%B7%20TG%2013.5.0-0284C7?style=for-the-badge" alt="Version 1.2.2 · TG 13.5.0" />
  <a href="https://t.me/KronoGramSupport">
    <img src="https://img.shields.io/badge/Telegram%20Support-%40KronoGramSupport-26A5E4?style=for-the-badge&logo=telegram&logoColor=white" alt="Telegram Support Group" />
  </a>
  <img src="https://img.shields.io/badge/Google%20Play-Coming%20Soon-1E293B?style=for-the-badge&logo=google-play&logoColor=00E5FF" alt="Coming Soon on Google Play" />
  <img src="https://img.shields.io/badge/License-GPLv2-0F172A?style=for-the-badge" alt="GPLv2 License" />
</p>

<p align="center">
  <a href="#screenshots">Screenshots</a> ·
  <a href="#key-features">Features</a> ·
  <a href="#building-from-source">Build</a> ·
  <a href="#support--community">Support</a> ·
  <a href="#credits">Credits</a> ·
  <a href="#privacy-policy--license">License</a>
</p>

---

**KronoGram** is an Android client built on the official **Telegram** source code. It keeps all of Telegram's speed and stability while adding **a Privacy Shield, Battery & Performance Advisor, Ghost Mode Pro, Hidden Vault 2.0, Liquid Glass effects, a Theme Studio, local automation rules, an on-device offline GGUF and multimodal BYOK AI assistant, offline voice transcription, a live DC monitor, and encrypted backups**.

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

## Key Features

### Privacy, Shield & Vault 2.0
- **Privacy Shield:** Live privacy audit dashboard with a real-time score, local block counters (telemetry, URL trackers, sponsored ads, and FCM pushes), and live SOCKS5/AI routing status.
- **Ghost Mode Pro:** Toggle everything in one tap or per behavior (don't mark messages/stories as read, block read receipts on voice/video notes, hide "typing..." and online status), with **read on reply**, **force offline after sending**, **per-chat whitelist/blacklist exceptions**, and manual *Mark as read*.
- **Public Privacy Mode & Quick Tile:** Instantly blur or hide previews, names, and avatars against shoulder surfing from KronoGram Settings or the native **Android Quick Settings Tile** (protected against lockscreen deactivation and honoring Privacy Settings lock).
- **Hidden Vault 2.0:** Hide chats, entire folders, and forums behind a discreet gesture (long-press the *KronoGram* title), locked with Biometrics, PIN, or Password, plus a **Decoy PIN** (opens an empty fake vault), **Panic PIN** (emergency wipe/logout synced across all active accounts), **dedicated Privacy Settings lock**, auto-lock, screenshot blocking, and muted notifications.
- **Persistent Anti-Delete Archive, Media Pre-Download & Visual Edit Diff:** Reliably stores deleted messages in a persistent local SQLite archive —with hardened support for **group photos, auto-delete timers, and forum topics** across server syncs— (with a **dedicated deleted messages viewer**, screenshot protection when privacy lock/Public Mode is active, direct installer/executable launch blocking, export/clear tools, and **configurable auto-delete** from `1 day–3 months` for full entries or media files only; always excluding Secret Chats, the Hidden Vault, and PIN-locked chats), includes **configurable incoming media pre-download** (Wi-Fi only by default or Wi-Fi & mobile data; granular filters by chat type —private chats, groups/supergroups, channels, and bots—, media type, and max file size `5–50 MB` or **unlimited size on Wi-Fi**) with an **auto-pruned isolated media store (250 MB / 1 GB with Wi-Fi unlimited)** and direct in-chat opening even after clearing cache, displays **inline visual word diffs** for edited message history, and persists local message unpinning across server syncs.
- **Unrestricted Media, Secure Sign-In & Discretion:** Reopen view-once photos, videos, and voice notes without limits, bypass screenshot/copy/forwarding restrictions, sign in seamlessly via **QR code or Passkey** (with **built-in guidance for password managers supporting privileged apps** such as Bitwarden or KeePassDX, a shortcut to password manager settings, and **one-tap privileged app JSON copy**), hide your phone number, block Secret Chats, and require confirmation before calling.

### Zero Telemetry, DC Monitor & Private Maps
- **One-Tap Zero Telemetry:** Blocks internal Telegram telemetry, Firebase Analytics, sponsored messages/videos, URL tracking parameters (`utm_*`, `fbclid`, `gclid`, etc.), and lets you disable Google Push (FCM).
- **DC Latency & Connection Monitor:** View your account's home datacenter, live MTProto socket state, active transport/proxy route, and run **real TCP 443 latency tests against DC 1–5**.
- **OpenStreetMap Maps:** Browse and share locations using OpenStreetMap tiles with local disk tile caching, SOCKS5 proxy support, and dark mode, without relying on Google Maps.

### Appearance & Themes
- **Liquid Glass & Frosted Glass:** Translucent blur or real-time glass refraction configurable per bar (Settings, Search, Bottom Bar, and Chats), or turned off to save battery.
- **Theme Studio & Floating Editor:** Create or clone `.attheme` themes with live preview, HSV/HEX/RGBA picker, WCAG contrast badge, undo/redo, and a floating live bubble over any screen.
- **Monet Themes & Dynamic Accent:** Live-refreshing *Monet Light*, *Dark*, and *AMOLED* themes on Android 12+, plus a **Dynamic Monet Accent** toggle that works on top of any theme.
- **UI Styles, Emojis & Extra Cleanup:** Switch between **Material You**, **iOS**, and **Classic** styles, pick from 6 redesigned full-scale adaptive app icons, install **interchangeable emoji packs** (Apple, System, Blobmoji, Twemoji, OpenMoji), adjust sticker scale (`50%–100%`), customize chat input buttons (including a **configurable typing action button**: `⋮` actions menu with link preview toggle, quick outgoing translate, plain/Regex find-and-replace, and attach, attach button only, or standard hide behavior) and quick shortcuts, hide the **Contacts and News** bottom tabs (from Settings or by long-pressing the tab directly), Stories, **floating Stories Camera / Compose FABs**, and **emoji statuses & Premium stars**, show ID/DC on profiles, and enjoy native localization across **16 languages**.

### Chats, Automation, Camera & Media
- **Customizable Folders:** Custom icons, 5 indicator styles, infinite swipe scroll, local *Favorites* and *Unread* folders, accurate unread chat counters synced across virtual folders, Hidden Vault, and Ghost Mode, **"Mark folder as read"** with configurable confirmation and a *"Don't ask again"* option, hide the "All Chats" tab, sort unread chats first, and persistent folder ordering across server syncs.
- **Krono Rules (Local Automation):** Create on-device keyword or regex rules (or pick built-in templates) scoped to *All chats*, *Groups*, *Channels*, or *Private chats* to **mute notifications**, **auto-mark as read**, or **log highlights**, always skipping Secret Chats, the Hidden Vault, and PIN-locked chats.
- **Content Filters 2.0, Chat Exporter & Productivity:** **Regex Content Filters 2.0** with built-in templates and clipboard export/import, **local chat history exporter** (`.html`, `.md`, `.json`, and `.txt`, with automatic 24 h cleanup), **one-step advanced forwarding** (no quote or no captions), custom swipe and double-tap actions, extended message details with estimated account age, send confirmations, unlimited local pinned chats, **up to 8 simultaneous accounts without Telegram Premium** (configurable in KronoGram Settings), "Delete for everyone" checked by default, timestamps with seconds, and "Go to first message".
- **Battery & Performance Advisor:** Guided top-level dashboard in KronoGram Settings that inspects real on-device RAM, hardware performance class, battery state, and thermal status (with zero extra permissions) to audit Glass effects, media autoplay, animations, and speed boosts. Includes **one-tap guided profiles** (*Max Battery*, *Balanced*, *Visual Quality*, and *Recommended for your device*), **per-item one-tap fixes**, **instant undo**, and **optional subtle high-drain alerts** (fully included in backup & restore).
- **Speed, Performance, Voice & Pro Camera:** Non-Premium **download and upload speed boost** (*Fast / Extreme*) with adaptive device scaling, manual performance class override, hardened voice-note recording with draft integrity validation, accurate Paint overlay alignment on still Live Photos, an optional toggle to prevent duplicate gallery copies for sent and in-app camera photos, enhanced **Camera2** controls (round-video default camera, **Pro front-fill flash** in warm/bright presets with adjustable intensity, wide-angle lens preference, OIS/EIS video stabilization, and photo quality presets), quick video speed controls (`0.5x–2x`), keep original filenames, cache cleaner, and a **built-in GitHub Releases updater** with configurable background checks, current-version changelog viewer, system notifications, redesigned download progress dialog, and SHA-256 verification.

### AI Assistant 2.0, Offline Voice & Translation 2.0
- **AI Assistant 2.0 (Offline GGUF, LAN & BYOK):** Run **100% offline `.gguf` models on device** (downloaded on demand or imported locally), auto-discover **Ollama / LM Studio / llama.cpp** servers on your LAN, or connect with your own API key to **Groq**, **Google Gemini**, **OpenRouter**, **Mistral**, or any OpenAI-compatible endpoint. Includes **multi-turn follow-up chat**, **AI Daily Unread Digest**, **photo analysis** (describe, OCR + translate, or custom Q&A), and **dependency-free PDF and plain-text document extraction**. Keys are encrypted on-device, with strict blocking in Secret Chats, the Hidden Vault, and PIN-locked chats.
- **Krono Voice 2.0 (Vosk + Cache):** Transcribe voice and video notes 100% offline via **Vosk** (8 languages), enable **auto-transcription for short incoming voice notes (<= 30s)** backed by a **persistent local LRU transcript cache**, or use one-tap **Transcribe & summarize (AI)**.
- **Free Translation 2.0:** Translate full chats and **outgoing messages before sending** (with per-chat language memory), toggle **dual-language display**, protect brands/terms with a **Do-Not-Translate glossary**, cache locally, and route over SOCKS5 proxy via **Google**, **Yandex**, **Lingva**, or **Telegram** (with zero silent fallback to Google when a private engine fails).

### Backups v4 & Notifications
- **Granular & Encrypted v4 Backups:** Back up and restore settings, rules, glossary, folders, `.attheme` themes, notifications, and (in password-encrypted manual backups) the Hidden Vault to Telegram Cloud (`@KronoGramCloudBot`), *Saved Messages*, or local `.kronogram` files with **AES-256-GCM passphrase encryption** (required when including the Hidden Vault; unencrypted auto-backups automatically exclude the Vault). Never exports login sessions, API keys, PINs, or embedded credentials in custom AI endpoint URLs, cleanly invalidates local caches (including Krono Rules) on restore or reset, and excludes sensitive local data from Android Auto Backup.
- **Reliable Notifications & Android Auto:** OEM anti-kill foreground service, background MTProto push connection, built-in Push Diagnostics Center, and native **Android Auto** support.

---

## Building from Source

<details>
<summary><strong>Show build requirements and instructions (for developers)</strong></summary>

<br />

For security, this repository omits Telegram API credentials (`API_ID` / `API_HASH`), `google-services.json`, and signing keystores.

**Requirements:** JDK 25 (auto-provisioned via Gradle toolchain, Java 21 bytecode compatibility) · Android SDK API 36 (`minSdk 24`, `targetSdk 36`) · Gradle 9.3.1 (`./gradlew`) · AGP 9.1.1.

1. **Telegram API Credentials (required to sign in):**
   Get your `App api_id` and `App api_hash` from [my.telegram.org](https://my.telegram.org) and add them to `secrets.properties` (copied from `secrets.properties.example`) or set them as environment variables:
   ```properties
   TELEGRAM_API_ID=12345678
   TELEGRAM_API_HASH=0123456789abcdef0123456789abcdef
   ```
2. **Firebase / FCM (optional):**
   The project builds cleanly without `app/google-services.json` using Telegram's built-in MTProto push. For FCM, place your file at `app/google-services.json` (see `app/google-services.json.example`).
3. **Debug Build (outputs `arm64-v8a`, `armeabi-v7a`, and `universal` APKs):**
   ```bash
   ./gradlew assembleDebug
   ```
   *(Pass `-Pabi=arm64-v8a` for a fast single-ABI local build).*
4. **Release Build (APK) or Google Play (AAB):**
   ```bash
   KEYSTORE_PATH="/path/to/keystore.jks" STORE_PASSWORD="..." KEY_ALIAS="..." KEY_PASSWORD="..." ./gradlew assembleRelease
   KEYSTORE_PATH="/path/to/keystore.jks" STORE_PASSWORD="..." KEY_ALIAS="..." KEY_PASSWORD="..." ./gradlew bundlePlay
   ```
   Artifacts are placed in `app/build/outputs/apk/` and `app/build/outputs/bundle/play/`.

</details>

---

## Support & Community

- **Telegram:** [@KronoGramSupport](https://t.me/KronoGramSupport)
- **Issues & Suggestions:** [GitHub Issues](https://github.com/acuicultor/KronoGram/issues)
- **Downloads & Releases:** [GitHub Releases](https://github.com/acuicultor/KronoGram/releases)

## Credits

- **Base Client:** [Telegram for Android](https://github.com/DrKLO/Telegram)
- **Forks & Inspiration:** [Nekogram](https://github.com/Nekogram/Nekogram), [AyuGram](https://github.com/AyuGram/AyuGram4A), [exteraGram](https://github.com/exteraSquad/exteraGram), [Cherrygram](https://github.com/arsLan4k1390/Cherrygram), [OctoGram](https://github.com/OctoGramApp/OctoGram), [OwlGram](https://github.com/OwlGramDev/OwlGram), [NekoX](https://github.com/NekoX-Dev/NekoX), [Telegram FOSS](https://github.com/Telegram-FOSS-Team/Telegram-FOSS), and [Forkgram](https://github.com/Forkgram/TelegramAndroid).
- **Open-Source Libraries:** [Vosk](https://alphacephei.com/vosk/), [AndroidX Media3](https://github.com/androidx/media), [OpenStreetMap](https://www.openstreetmap.org/), [Lingva Translate](https://github.com/thedaviddelta/lingva-translate), [JLaTeXMath](https://github.com/opencollab/jlatexmath), and [Markwon](https://github.com/noties/Markwon).

## Privacy Policy & License

- **Privacy Policy:** [PRIVACY_POLICY.en.md](PRIVACY_POLICY.en.md) · [Español](PRIVACY_POLICY.md) · [Web version](https://acuicultor.github.io/KronoGram/privacy-policy.html?lang=en)
- **License:** Free software under the **GNU General Public License v2.0 (GPLv2)** — see [LICENSE](LICENSE).
