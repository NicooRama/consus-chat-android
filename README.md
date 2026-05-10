# Consus Chat (Android)

A ChatGPT-style Android client for the [`consus-ai`](../consus-ai) FastAPI backend.

- **Stack:** Kotlin · Jetpack Compose · Material 3 · OkHttp
- **Features:** streaming responses (`POST /chat/stream`), markdown rendering, voice input via mic recording (uploaded as `audio` multipart, transcribed by Whisper on the backend)

## Setup

1. Open `consus-chat-android/` in Android Studio (Ladybug or newer). On first open, Studio will generate `gradlew` / `gradlew.bat` / `gradle/wrapper/gradle-wrapper.jar` from the `gradle-wrapper.properties` already in the repo. (CLI alternative: from any machine that already has Gradle 8.x installed, run `gradle wrapper` in the project root.)
2. Let Gradle sync. Required: JDK 17, Android SDK 35.
3. Run the app on emulator or device. The base URL defaults to **`https://kaizenrecord.com/consus-ai/api`**. On first launch, open **Settings** (gear icon) and paste the **API key** (matches `API_KEY` in `consus-ai/.env` on the server).
4. For local development against a FastAPI server on your machine: run `py src/api/main.py` from the `consus-ai` folder, then in Settings change the base URL to `http://10.0.2.2:8000` (Android emulator) or `http://<lan-ip>:8000` (physical device).

## How it talks to the backend

| App action | HTTP call |
|---|---|
| Type + Send | `POST /chat/stream` with `text`, `session_id` |
| Mic + Stop | `POST /chat/stream` with `audio=@file.m4a`, `session_id` |
| New chat | Generates a new client-side `session_id` (UUID) so the backend's checkpointer starts a fresh thread |

Auth is via the `X-API-Key` header. The streaming endpoint returns chunked `text/markdown` which the app appends into the active assistant bubble.

## Project layout

```
app/src/main/
├── AndroidManifest.xml
├── java/com/consus/chat/
│   ├── ConsusApp.kt           # Application; wires SettingsRepository + ConsusApi
│   ├── MainActivity.kt        # Compose host + nav graph
│   ├── audio/AudioRecorder.kt # MediaRecorder → m4a file
│   ├── data/
│   │   ├── SettingsRepository.kt   # DataStore-backed base URL + API key
│   │   └── api/ConsusApi.kt        # OkHttp client; sendText / streamText / streamAudio
│   └── ui/
│       ├── chat/      # ChatScreen, ChatViewModel, message bubbles
│       ├── settings/  # SettingsScreen, SettingsViewModel
│       └── theme/     # Material 3 theme
└── res/
    ├── values/{strings,themes,colors}.xml
    └── xml/network_security_config.xml   # allows cleartext to 10.0.2.2/localhost only
```

## Notes

- Cleartext HTTP is permitted only for `10.0.2.2`, `localhost`, `127.0.0.1` (see `network_security_config.xml`). For anything else, terminate TLS in front of the FastAPI server.
- The mic button is tap-to-record / tap-to-stop. Recordings are 16 kHz mono AAC in an MP4 container (`.m4a`), which Whisper accepts directly.
- Multi-conversation history is intentionally out of scope for this first cut. "New chat" rotates the `session_id`, dropping the supervisor's per-thread memory on the backend side too.
