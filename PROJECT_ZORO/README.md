# PROJECT ZORO — Mission 07

A separate native Android project inside the existing Tony repository. Existing STARK project files are kept separate.

## Mission 07 features
- Native dark emerald command-center UI
- Local conversation history (up to 100 exchanges)
- Tamil speech-recognition intent and Android text-to-speech
- Voice on/off and clear-memory controls
- Configurable OpenAI-compatible chat-completions connector
- Endpoint and model name saved locally; API key held in app memory only and cleared when the app process closes
- HTTPS-only remote endpoint policy
- Clear offline/unconfigured state: the app does not pretend a placeholder response is an AI answer

## Configure an AI endpoint
Open **AI SETTINGS**, enter an HTTPS base URL ending in `/v1` (or a full `/chat/completions` URL), model name, and optional bearer API key. The provider must implement the OpenAI-compatible `/chat/completions` request/response format.

No provider account, model, paid API, or API key is bundled. Any provider charges depend on the provider selected by the user. For zero-cost experimentation, use a compatible service that explicitly offers a free tier; check its terms and limits first.

## Privacy and limitations
- Messages are sent to the configured provider when the user presses Send.
- The API key is not written to local preferences, but remains in app memory while the process is alive.
- Conversation history is stored locally in Android SharedPreferences; it is not separately encrypted in this version.
- This connector currently sends each prompt as a standalone user message; multi-turn context and on-device offline model runtime are future missions.
- Do not use an untrusted provider endpoint. HTTPS protects transport to the configured host but does not control that provider's data retention.

## Build
The GitHub Actions workflow at `.github/workflows/project-zoro.yml` builds a debug APK from this folder and uploads it as an artifact.

Target: Android 8.0+ (API 26+), first device OPPO CPH2665 / Android 16.
