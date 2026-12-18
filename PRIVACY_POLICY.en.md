# KronoGram Privacy Policy

**Last updated:** December 18, 2026  
**Application:** KronoGram (`com.rcuenca.kronogram`)  
**Developer:** Ramón Cuenca (`acuicultor`)  
**Contact Email:** [ramoncuenca4@gmail.com](mailto:ramoncuenca4@gmail.com)  
**Source Code:** [https://github.com/acuicultor/KronoGram](https://github.com/acuicultor/KronoGram)

> 🇪🇸 [Leer esta Política de Privacidad en Español](PRIVACY_POLICY.md)

---

## 1. Important Notice & Relationship with Telegram

**KronoGram** is an **independent, open-source** Android messaging client built upon the official Telegram for Android source code under the **GNU GPLv2** license.  
KronoGram is **not affiliated with, sponsored by, or endorsed by Telegram FZ-LLC**.

KronoGram **does not operate its own backend servers** to collect, store, or process your messages, contacts, media files, API keys, or personal information. We do not sell user data and we do not include any third-party advertising networks.

---

## 2. Data Collected or Processed by KronoGram

### 2.1. Data Collected by the KronoGram Developer
The developer of KronoGram **does not collect, receive, or store** any of your personal data, messages, contacts, location, or advertising identifiers on external servers.

- Firebase Analytics and Google Advertising ID collection are **disabled by default** in the application manifest (`firebase_analytics_collection_enabled = false`, `google_analytics_adid_collection_enabled = false`).

### 2.2. Data Stored Strictly Locally on Your Device
To provide KronoGram's custom features, the app stores the following data solely within Android's private application storage on your device:

- **Preferences & Local Automations:** appearance settings, custom `.attheme` themes, custom folder configuration, favorites, translation glossary, content filters, Krono Rules, and privacy toggles (evaluated 100% on-device).
- **Hidden Vault 2.0 & Privacy Lock:** the local list of hidden chat/folder IDs, locked chats, and lock preferences. Primary, **Decoy**, and **Panic** passcodes are stored exclusively as salted cryptographic hashes (**PBKDF2-HMAC-SHA256**), never in plaintext.
- **AI Assistant API Keys (optional, only if configured by you):** encrypted at rest using **Android Keystore (AES-256-GCM)** and strictly excluded from backups.
- **Anti-Delete Archive & Local Edit History (optional, disabled by default):** stored in isolated local SQLite databases (`krono_anti_delete.db` with preserved media in `krono_antidelete_media/`, and `krono_edit_history.db`), automatically excluding Secret Chats and Hidden Vault chats, and clearable at any time.
- **Offline AI (`.gguf`) & Voice (Vosk) Models:** on-device model packages downloaded on demand or imported locally into private app storage so inference runs 100% offline.

---

## 3. Third-Party Services Connected by the App

Depending on the features you choose to use, your device communicates directly with the following external services, each governed by its own privacy policy:

### 3.1. Telegram FZ-LLC (Core Messaging Infrastructure)
To sign in, send and receive messages, sync contacts, place VoIP calls, and access cloud media, KronoGram connects directly to official Telegram servers using the MTProto protocol.
- Data handled: phone number, profile details, contacts (only when you grant permission), messages, media, and technical metadata required for messaging.
- Telegram Privacy Policy: [https://telegram.org/privacy](https://telegram.org/privacy)

### 3.2. AI Assistant (100% Optional, Disabled by Default)
KronoGram includes an optional AI assistant for summarizing unread messages, drafting replies, and proofreading text. **No message content is ever sent** unless you explicitly enable the feature, configure a provider, and tap an AI action.
- **On-Device AI (100% Offline `.gguf`):** you may import local `.gguf` files or download verified models on demand over HTTPS (`huggingface.co` / `github.com`). Inference runs entirely on your device with zero network traffic.
- **Private Local Servers (recommended for maximum privacy):** you may connect to your own local server (such as Ollama or LM Studio on your local network) so no data ever leaves your network.
- **Supported Cloud Providers (using your own API key):** Groq ([Policy](https://groq.com/privacy-policy/)), Google Gemini ([Policy](https://policies.google.com/privacy)), OpenRouter ([Policy](https://openrouter.ai/privacy)), or Mistral AI ([Policy](https://mistral.ai/terms/#privacy-policy)).
- **Built-in Safeguards:** Secret Chats and Hidden Vault chats are blocked by default from being sent to remote AI endpoints, and sender names can be anonymized before dispatch.
- **AI-Generated Content Notice:** AI responses are automatically generated and may contain inaccuracies. Users are responsible for reviewing generated content before sending or relying on it.

### 3.3. Message Translation (Optional)
Only when you explicitly tap to translate a message or chat is the selected text sent to the provider you chose in Settings (with zero silent fallback to Google if Lingva or Yandex is selected and fails):
- **Telegram** (native Telegram translation)
- **Google Translate** (`translate.googleapis.com`) — [Google Privacy Policy](https://policies.google.com/privacy)
- **Yandex Translate** (`translate.yandex.net`) — [Yandex Privacy Policy](https://yandex.com/legal/confidential/)
- **Lingva Translate** (`lingva.ml`, privacy-friendly open-source proxy)

### 3.4. Maps & Location Sharing (OpenStreetMap)
Only when you open a map or share a location does the app request map tiles from **OpenStreetMap** (`tile.openstreetmap.org`), subject to the OpenStreetMap Foundation Privacy Policy: [https://osmfoundation.org/wiki/Privacy_Policy](https://osmfoundation.org/wiki/Privacy_Policy).

### 3.5. Offline Voice Transcription (Alpha Cephei / Vosk)
Voice note audio is transcribed **100% on-device** and is never uploaded to any transcription server. Only on first use of a selected language does KronoGram download the corresponding speech model archive over HTTPS from `alphacephei.com`.

### 3.6. Push Notifications (Google Firebase Cloud Messaging — FCM)
The Google Play edition may use **Firebase Cloud Messaging (FCM)** to deliver encrypted background push notifications reliably. You can disable FCM at any time in *KronoGram Settings → Privacy*.
- Google / Firebase Privacy Policy: [https://firebase.google.com/support/privacy](https://firebase.google.com/support/privacy)

### 3.7. Update Checks (GitHub Edition Only)
In standalone builds distributed outside Google Play, optional update checks query the public GitHub Releases API (`api.github.com`) without transmitting device identifiers. In the Google Play edition, all app updates are delivered exclusively through Google Play Store.

---

## 4. Android Permissions Used

KronoGram requests Android permissions strictly in context when you use the corresponding feature:

| Permission | Purpose |
| :--- | :--- |
| **Internet & Network State** | Connect to Telegram servers and optional services you enable. |
| **Notifications (`POST_NOTIFICATIONS`)** | Display incoming message and call notifications. |
| **Contacts (`READ_CONTACTS`, `WRITE_CONTACTS`)** | Optional; sync your address book with Telegram to discover contacts. |
| **Camera & Microphone (`CAMERA`, `RECORD_AUDIO`)** | Capture photos/videos, record voice/video notes, and make voice/video calls. |
| **Location (`ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`)** | Optional; share a static or live location in a chat. |
| **Media & Files (`READ_MEDIA_*`)** | Select and send photos, videos, audio, or documents and save downloaded media. |
| **Biometrics (`USE_BIOMETRIC`)** | Lock access to the app or Hidden Vault using fingerprint/face authentication (biometric data never leaves Android's secure hardware). |
| **Bluetooth & Audio (`BLUETOOTH_CONNECT`, `MODIFY_AUDIO_SETTINGS`)** | Route audio to headsets and hands-free devices during calls and voice playback. |
| **Phone & Calls (`READ_PHONE_STATE`, `MANAGE_OWN_CALLS`, `USE_FULL_SCREEN_INTENT`)** | Display full-screen incoming VoIP calls and pause Telegram calls during regular cellular calls. |
| **Display Over Other Apps (`SYSTEM_ALERT_WINDOW`)** | Floating Picture-in-Picture video player and Floating Live Theme Editor. |

---

## 5. Data Security

KronoGram applies defense-in-depth security measures:
- **Encryption in transit & proxy routing:** Telegram communications use encrypted MTProto, and all remote AI, translation, map, update, and model connections enforce **HTTPS/TLS** (with insecure redirects blocked and automatic **SOCKS5** proxy routing when enabled in Telegram).
- **Encryption at rest:** AI API keys are encrypted with **Android Keystore (AES-256-GCM)**, and Hidden Vault credentials are hashed with salted **PBKDF2-HMAC-SHA256**.
- **Screen & clipboard privacy:** Screenshot/recents protection (`FLAG_SECURE`) in Hidden Vault and Public Mode, exclusion of hidden chats from Android share sheets and launcher shortcuts, sensitive clipboard tagging (`EXTRA_IS_SENSITIVE`) on Android 13+, and automatic temporary clipboard cache cleanup when moving to the background.
- **Backup & transfer exclusions:** both portable `.kronogram` backups and **Android Auto Backup / device-to-device transfer rules** (`krono_backup_rules.xml`, `krono_data_extraction_rules.xml`) strictly exclude Hidden Vault hashes/passcodes, encrypted AI API keys, the Anti-Delete archive, and local edit history. A configurable Panic PIN also supports immediate emergency wipe or logout.

---

## 6. Data Retention & Account Deletion

KronoGram does not maintain its own user database. You remain in full control of your data:

1. **Delete your Telegram account and all cloud messaging data:**
   - Via Telegram's official deactivation portal: [https://my.telegram.org/auth?to=deactivate](https://my.telegram.org/auth?to=deactivate)
   - Or inside the app under *Settings → Privacy and Security → If Away For (Account Self-Destruct)*.
2. **Delete your KronoGram cloud configuration backups:**
   - Go to *KronoGram Settings → Backup → Delete Cloud Backup* (or delete the backup file in your *Saved Messages*).
3. **Delete all local KronoGram data (Hidden Vault, themes, local edit history, API keys, cache):**
   - Go to *Android Settings → Apps → KronoGram → Storage → Clear data*, or uninstall the application.

---

## 7. Children's Privacy

KronoGram is not directed at children under 16 years of age (or the minimum legal age required to use Telegram in your jurisdiction). We do not knowingly collect personal data from children. If you are a parent or guardian and believe a child has submitted personal data on Telegram, please consult [Telegram's Privacy Policy](https://telegram.org/privacy) or contact us.

---

## 8. Changes to This Privacy Policy

We may update this Privacy Policy from time to time to reflect technical updates, new features, or legal and Google Play requirements. Any updates will be posted on this page with an updated "Last updated" date.

---

## 9. Contact Us

If you have any questions or privacy requests regarding KronoGram, please contact:

- **Developer:** Ramón Cuenca (`acuicultor`)
- **Email:** [ramoncuenca4@gmail.com](mailto:ramoncuenca4@gmail.com)
- **Official Repository:** [https://github.com/acuicultor/KronoGram](https://github.com/acuicultor/KronoGram)
