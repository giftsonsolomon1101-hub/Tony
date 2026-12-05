# PROJECT ZORO — Mission 06

This folder is a separate Android project inside the existing Tony repository. Existing STARK files and workflows are not modified.

## Build
The GitHub Actions workflow at `.github/workflows/project-zoro.yml` builds a debug APK from this folder and uploads it as an artifact.

## Current build scope
- Native Android command-center UI (black and emerald theme)
- Local conversation history (up to 100 exchanges)
- Tamil speech-recognition intent and Android text-to-speech
- Voice on/off and clear-memory controls

## Not yet included in this build
This is a build-validation foundation, not the complete Mission 05 AI. A real online provider connector and a compatible on-device model runtime still need to be integrated and tested separately. Do not treat the placeholder response as a connected AI model.

Target: Android 8.0+ (API 26+), first device OPPO CPH2665 / Android 16.
