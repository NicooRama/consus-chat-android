# Consus Chat (Android + Wear OS)

Clients for the [`consus-ai`](../consus-ai) FastAPI backend: a ChatGPT-style phone app and
a voice-only watch app.

- **Stack:** Kotlin · Jetpack Compose · Material 3 / Wear Compose · OkHttp
- **Phone:** streaming responses (`POST /chat/stream`), markdown rendering, voice input via
  mic recording (uploaded as `audio` multipart, transcribed by Whisper on the backend)
- **Watch:** tap → speak → the backend answers → the watch reads the answer out loud

## Modules

| Module | What it is |
|---|---|
| `:shared` | Android library: `ConsusApi` (SSE client), `SettingsRepository`, `AudioRecorder`, `SpeechTranscriber`, `SettingsSync` |
| `:app` | Phone app (`com.consus.chat`) |
| `:wear` | Wear OS app — same `applicationId`, which is what lets the Data Layer route between them |

## Setup

1. Open `consus-chat-android/` in Android Studio (Ladybug or newer). On first open, Studio
   will generate `gradlew` / `gradlew.bat` / `gradle/wrapper/gradle-wrapper.jar` from the
   `gradle-wrapper.properties` already in the repo. (CLI alternative: from any machine that
   already has Gradle 8.x installed, run `gradle wrapper` in the project root.)
2. Let Gradle sync. Required: JDK 17+, Android SDK 35.
3. Run the phone app. The base URL defaults to **`https://kaizenrecord.com/consus-ai/api`**.
   On first launch, open **Settings** (gear icon) and paste the **API key** (matches
   `API_KEY` in `consus-ai/.env` on the server).
4. For local development against a FastAPI server on your machine: run `py src/api/main.py`
   from the `consus-ai` folder, then in Settings change the base URL to
   `http://10.0.2.2:8000` (Android emulator) or `http://<lan-ip>:8000` (physical device).

### Installing on the phone over Wi-Fi

`install-phone.ps1` mirrors the watch script. Pair once (Developer options → Wireless
debugging → *Pair device with pairing code*), then reuse the address from the Wireless
debugging main screen — it is a **different port** than the pairing one, and it changes on
reboot.

```powershell
# first time
.\install-phone.ps1 -PairAddress 192.168.1.31:37155 -PairCode 429518 -PhoneAddress 192.168.1.31:41233 -Build
# afterwards
.\install-phone.ps1 -PhoneAddress 192.168.1.31:41233 -Build
```

`push-apk.ps1` remains the cable-free-but-USB fallback: it copies the APK over MTP into the
phone's `APKs` folder, and you tap it there to install.

## Wear OS app

Voice-first: one screen, one big button, no keyboard anywhere.

### Installing it

The watch has no usable USB port, so the install goes over wireless debugging.

1. Unlock Developer options: **Settings → About watch → Software info →** tap *Software
   version* seven times.
2. **Settings → Developer options →** enable *ADB debugging* and *Debug over Wi-Fi*.
3. Make sure the watch is really on Wi-Fi. Galaxy Watches route data through the phone
   over Bluetooth and will happily sit there without joining a network — if no `IP:port`
   appears, connect it by hand under **Settings → Connections → Wi-Fi**.

```powershell
.\install-wear.ps1 -WatchAddress 192.168.1.42:5555 -Build
```

Newer Wear OS builds use the phone-style pairing-code flow instead. Then pair once, with
the address from the *pairing* dialog and the (different) address from the Wireless
debugging main screen:

```powershell
.\install-wear.ps1 -PairAddress 192.168.1.42:37155 -PairCode 429518 -WatchAddress 192.168.1.42:41233 -Build
```

Either way the watch shows an *Allow debugging?* prompt on first connect — accept it.

That installs the **release** variant: R8-minified, resource-shrunk and not debuggable —
~2.9 MB instead of the ~26 MB debug APK. Add `-Variant debug` when you actually need a
debuggable build.

Both variants of both apps are signed with the **debug keystore** on purpose
(`signingConfigs` in `app/` and `wear/build.gradle.kts`). That keeps one certificate across
phone and watch, which is what the Data Layer requires, and means any variant upgrades any
other in place. It also means these APKs are not fit for Play Store distribution — this is
a personal sideload.

The R8 rules that keep `kotlinx.serialization` alive live in `shared/consumer-rules.pro`,
so both apps inherit them from `:shared`.

### Configuring it

The watch never asks for a URL or an API key. The phone pushes both over the Wearable Data
Layer: **phone app → Settings → Send to watch** (every *Save* also republishes them). The
watch pulls the same data item on launch, so installing the watch app after the fact still
picks up whatever the phone published last.

That routing only works because `:app` and `:wear` share the `com.consus.chat`
`applicationId` **and** a signing key — both debug builds from the same machine satisfy
that. If you ever sign them with different keys, the sync silently does nothing.

### How a turn works

```
tap mic
  ├─ STT on the watch  → SpeechRecognizer (es-AR) → POST /chat/stream  text=…
  └─ STT on the backend → MediaRecorder m4a       → POST /chat/stream  audio=@…
        ↓ SSE
   event: phase      → progress line under the clock
   event: token      → appended to the answer, and fed to TextToSpeech sentence by sentence
   event: ui_blocks  → rendered as cards, never spoken
   event: done       → stops once TextToSpeech drains its queue
```

Opening the app — or raising your wrist while it is open — starts a turn on its own
(`MainActivity.onResume` → `VoiceViewModel.onAppForegrounded`), so the common case needs no
tap at all. Walking into the settings screen cancels that auto-started turn.

Only `token` text ever reaches `Speaker`. The cards are shown and stay silent, which is why
`feedSpeech()` is reachable from exactly one place in `VoiceViewModel`.

Both STT paths hit the same endpoint — the backend already accepts either `text` or `audio`
on `/chat/stream`, so nothing on the server side changed for the watch.

The toggle lives in the watch's own settings (**Ajustes → Transcribir acá**):

| Mode | What happens | When it wins |
|---|---|---|
| **On-device** (default) | Google's recognizer transcribes on the watch, only text is uploaded | Fast, small uploads, survives a weak link |
| **Backend** | The watch records `.m4a` and uploads it; Whisper transcribes | Better with names, jargon and heavy accents |

**Ajustes → Cortar por silencio** ends a recording once you stop talking, instead of making
you tap again. It only affects the upload path: `MediaRecorder` has no VAD, so
`VoiceViewModel` polls `maxAmplitude()` every 100 ms, waits for speech to start, and cuts
after 1.5 s below the floor (plus a 5 s "never heard anything" bail-out and a 30 s cap).
The on-device recognizer already ends on silence by itself, so the toggle is a no-op there.
The amplitude thresholds are constants in `VoiceViewModel` — expect to tune them for your
watch's mic.

That same meter runs **regardless of the toggle**, because it also decides whether the take
is worth uploading at all: under 300 ms of voiced audio, the recording is deleted and the
watch says "No te escuché". Silence must never reach Whisper, which responds to it by
inventing subtitle lines that the agent then dutifully answers. The backend rejects such
takes too (HTTP 422), so the guard holds even if the thresholds are wrong.

The screen is pinned on while a turn is running and released 10 s after going idle, letting
the watch sleep on its own schedule. Raising your wrist then starts the next turn.

Answers are spoken sentence by sentence as they stream, so the watch starts talking before
the backend has finished writing. Markdown is stripped before it reaches the TTS engine.

## How it talks to the backend

| App action | HTTP call |
|---|---|
| Type + Send (phone) | `POST /chat/stream` with `text`, `session_id` |
| Mic + Stop (phone) | `POST /chat/stream` with `audio=@file.m4a`, `session_id` |
| Mic (watch, on-device STT) | `POST /chat/stream` with `text`, `session_id` |
| Mic (watch, backend STT) | `POST /chat/stream` with `audio=@file.m4a`, `session_id` |
| New chat | Generates a new client-side `session_id` (UUID) so the backend's checkpointer starts a fresh thread |

Auth is via the `X-API-Key` header. The streaming endpoint returns SSE frames
(`phase` / `token` / `ui_blocks` / `done` / `error`).

The watch keeps its own persisted `session_id` (`watch-<uuid>`), so its conversation memory
is independent from the phone's.

## Project layout

```
shared/src/main/java/com/consus/chat/
├── audio/            # AudioRecorder (MediaRecorder → m4a), SpeechTranscriber (SpeechRecognizer)
├── data/
│   ├── SettingsRepository.kt   # DataStore-backed base URL + API key
│   └── api/ConsusApi.kt        # OkHttp client; sendText / streamText / streamAudio
└── sync/SettingsSync.kt        # phone → watch credential push over the Data Layer

app/src/main/java/com/consus/chat/
├── ConsusApp.kt      # Application; wires SettingsRepository + ConsusApi
├── MainActivity.kt   # Compose host + nav graph
└── ui/{chat,settings,history,theme}/

wear/src/main/java/com/consus/chat/wear/
├── WearApp.kt              # Application
├── MainActivity.kt         # Wear Compose host, mic permission, swipe-dismiss nav
├── VoiceViewModel.kt       # Idle → Listening → Thinking → Speaking
├── data/WearPrefs.kt       # STT mode + persisted session id (watch-local)
├── speech/Speaker.kt       # TextToSpeech, Spanish voice, sentence queueing, audio focus
├── sync/SettingsSyncService.kt  # WearableListenerService → shared SettingsRepository
└── ui/{VoiceScreen,WatchSettingsScreen,theme}
```

## Notes

- Cleartext HTTP is permitted only for `10.0.2.2`, `localhost`, `127.0.0.1` and one LAN IP
  (see each module's `network_security_config.xml`). For anything else, terminate TLS in
  front of the FastAPI server.
- The mic button is tap-to-record / tap-to-stop. Recordings are 16 kHz mono AAC in an MP4
  container (`.m4a`), which Whisper accepts directly.
- The watch keeps the screen on while its activity is visible — a screen that sleeps
  mid-answer takes the TTS session with it.
- Multi-conversation history is intentionally out of scope. "New chat" rotates the
  `session_id`, dropping the agent's per-thread memory on the backend side too.
