# VaniLegal · वाणी लीगल

A production-oriented Android dictation assistant for Rajasthan legal practice. VaniLegal floats above WPS Office, Microsoft Word, Google Docs, WhatsApp, and other apps; records 16 kHz mono audio; transcribes it with Whisper or Sarvam AI; refines it with a strict legal-Hindi formatter; and inserts the result at the active cursor.

The UI is Kotlin + Jetpack Compose (Material 3), optimized for large landscape tablets such as the Lenovo Yoga Tab Plus on Android 14+. The project also supports Android 8.0+ (API 26), but Android 14+ is the primary verification target.

## What is implemented

- **Non-focusable system overlay** using `WindowManager` + `TYPE_APPLICATION_OVERLAY`
  - `FLAG_NOT_FOCUSABLE` and `FLAG_NOT_TOUCH_MODAL` preserve the cursor and keyboard focus in the target app.
  - Draggable, collapsible Compose pill with live waveform, mic/processing states, mode selector, punctuation bar, new line, undo, and one-tap paste fallback.
  - Split-screen/rotation-aware bounds clamping and stylus hover/tap feedback.
- **Cursor-aware accessibility injection**
  - Tracks focused editable nodes and text-selection changes.
  - Uses `ACTION_SET_TEXT` to splice at the selection and restore the cursor.
  - Falls back to clipboard + global/node paste for WPS/Word custom document canvases.
  - Conservative undo only for the latest direct insertion in the same unchanged field.
- **Foreground microphone service**
  - Required persistent notification with a stop action.
  - 16 kHz, mono, 16-bit PCM WAV recording through `AudioRecord`.
  - Amplitude metering, configurable sensitivity, and silence auto-stop after 2.5 seconds by default.
  - Manual tap-to-stop mode and a 10-minute safety limit.
- **Two-stage speech pipeline**
  - Stage A: Groq `whisper-large-v3`, OpenAI `whisper-1`, or Sarvam AI `saarika:v2`.
  - Stage B: Groq/OpenAI `gpt-4o-mini` or Gemini `2.5-flash`.
  - Embedded Rajasthan Court Hindi system prompt, Bhadra/Hanumangarh pleading register, supplied court headers, authentic Urdu-Hindi vocabulary, numeral/citation preservation, and spoken formatting commands.
  - Strict zero-hallucination contract: correction, punctuation, and approved spelling only—never added facts, summaries, or legal arguments.
- **Encrypted configuration**
  - API keys and settings stored with `EncryptedSharedPreferences` and an Android Keystore master key.
  - If secure storage is unavailable, the app fails closed for secrets instead of downgrading to plain text.
  - Custom legal dictionary editor, provider selectors, sensitivity, auto-stop, refinement, and paste controls.
- **Setup wizard and tablet dashboard**
  - Overlay, microphone, accessibility, notification, and provider-key checks.
  - Adaptive navigation rail on wide screens and bottom navigation on compact screens.
  - English and Hindi UI resources.

## Project layout

```text
app/src/main/
├── AndroidManifest.xml
├── kotlin/com/vanilegal/app/
│   ├── MainActivity.kt
│   ├── VaniLegalApplication.kt
│   ├── audio/
│   │   ├── AudioRecorderManager.kt
│   │   └── VoiceActivityDetector.kt
│   ├── core/
│   │   ├── LegalLexicon.kt
│   │   ├── LegalPromptBuilder.kt
│   │   └── TextInjectionPlanner.kt
│   ├── data/
│   │   ├── TranscriptionRepository.kt
│   │   ├── model/
│   │   ├── preferences/SettingsRepository.kt
│   │   └── remote/
│   ├── di/
│   │   ├── AppContainer.kt
│   │   └── NetworkModule.kt
│   ├── service/
│   │   ├── FloatingOverlayService.kt
│   │   ├── LegalDictationAccessibilityService.kt
│   │   └── OverlayUiState.kt
│   └── ui/
│       ├── VaniLegalApp.kt
│       ├── MainViewModel.kt
│       ├── components/
│       ├── overlay/FloatingOverlayContent.kt
│       ├── screens/
│       └── theme/
├── res/xml/accessibility_service_config.xml
└── res/values*/…
app/src/test/kotlin/com/vanilegal/app/
├── audio/VoiceActivityDetectorTest.kt
└── core/
    ├── LegalPromptBuilderTest.kt
    └── TextInjectionPlannerTest.kt
```

## Build

Requirements:

- JDK 17
- Android SDK 35
- Gradle 8.9 (the wrapper is included)

Set `sdk.dir` in `local.properties`, or set `ANDROID_HOME`, then run:

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Release builds are minified and resource-shrunk. Add your own signing configuration before distributing a release build; no signing keys are included.

GitHub Actions runs debug/release assembly, unit tests, and lint on every push and pull request.

## First-run setup

1. Open VaniLegal and complete the setup wizard.
2. Allow **Display over other apps**.
3. Allow **Microphone** and, on Android 13+, **Notifications**.
4. Open Accessibility settings and enable **VaniLegal Dictation**.
5. Add provider keys in the dashboard:
   - Groq key can be used for both Whisper and GPT-4o mini.
   - Or use OpenAI for Whisper/refinement.
   - Or use Sarvam AI for speech and Groq/OpenAI/Gemini for refinement.
6. Choose **Court Hindi**, **General Hindi**, or **English/Hinglish**.
7. Tap **Start floating assistant**.
8. Open the target document, place the cursor, and tap the floating mic.

API keys are sent only to the selected provider over HTTPS. They are never placed in URLs or request logs.

## Providers

| Stage | Provider | Model / endpoint |
|---|---|---|
| Speech | Groq | `whisper-large-v3` · `/openai/v1/audio/transcriptions` |
| Speech | OpenAI | `whisper-1` · `/v1/audio/transcriptions` |
| Speech | Sarvam AI | `saarika:v2` · `/speech-to-text` |
| Refinement | Groq / OpenAI | `gpt-4o-mini` · `/chat/completions` |
| Refinement | Gemini | `gemini-2.5-flash` · `:generateContent` |

If refinement fails or its key is missing, VaniLegal inserts the raw transcript rather than losing dictated content and shows a warning in the overlay.

## Android mechanics and compatibility notes

- The overlay is deliberately **not focusable**. Tapping its controls does not dismiss the target app's soft keyboard or cursor.
- The overlay mode menu also uses a non-focusable popup for the same reason.
- Standard `EditText` and WebView editors normally support direct cursor insertion.
- WPS Office, Microsoft Word, and some custom document renderers do not expose a conventional editable node. VaniLegal then copies the text and attempts the focused node's paste action. If the OS/app blocks it, the overlay keeps a **Paste now** button for a one-tap retry after you return to the document.
- Android restricts background clipboard access. If clipboard fallback is denied, direct accessibility insertion remains the preferred path; the overlay reports the failure instead of silently claiming success.
- Undo is intentionally limited to the latest direct insertion whose field and text are unchanged. Clipboard-paste fallback should be undone in the target app.
- Do not disable the battery restriction for reliable long dictation sessions on OEM tablets.
- The accessibility service must remain enabled for direct injection. The app does not use `INJECT_EVENTS` or synthesize keyboard events.

## Privacy and legal use

- Audio is written only to `dictation_cache` inside the app cache and deleted after transcription, cancellation, or failure.
- Transcripts are transmitted to the speech and refinement providers you select. VaniLegal has no backend and uploads nothing to its own server.
- Review each provider's data-retention and confidentiality terms before dictating sensitive matters.
- Verify every name, date, amount, citation, and factual statement before filing. VaniLegal formats dictation; it does not provide legal advice.

## Tests

Unit tests cover:

- Cursor splicing and selection replacement
- Conservative undo behavior
- Legal prompt/lexicon and zero-hallucination instructions
- Dictionary validation and normalization
- VAD silence timing and sensitivity thresholds

Device-level validation should still cover the exact WPS/Word builds, Lenovo pen behavior, split-screen sizes, and OEM clipboard policies used in practice.
