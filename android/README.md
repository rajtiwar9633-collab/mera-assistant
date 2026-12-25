# FRIDAY Android test project

This is an additive, side-by-side Android project. It does not replace the workflow-generated F4 build. Its application ID is `com.mera.assistant.next`, so it installs separately and cannot update or overwrite an existing FRIDAY installation.

## Target and build

- Android 8.1 (API 27) is supported (`minSdk 26`, `targetSdk 28`). The project compiles against API 34 using Java 17 and Gradle 8.7.
- Run the `Build FRIDAY Android test` GitHub Actions workflow to assemble the APK and download its artifact. Voice models are downloaded during CI and bundled into the APK for offline recognition.
- The app requires microphone permission; contacts and calling require their respective runtime permissions. Brightness needs the Android "modify system settings" grant. Gestures and WhatsApp send/type actions require enabling the FRIDAY accessibility service in Android settings.
- OPPO battery management may stop background listening; allow the app to autostart and exempt it from battery optimization if continuous listening is desired.

## Preserved behavior

This test project carries forward F4's offline wake-word and command recognition, Hindi/English dictation modes, app launching, calling and contact lookup, WhatsApp message preparation and confirmation, YouTube search, Snapchat sharing, torch/volume/brightness/network settings, alarms/timers, time/battery status, local remember/forget, saver mode, and accessibility gestures/text entry.

The screenshot command remains unavailable on API 27 because Android's global screenshot accessibility action requires API 28 or later. TTS quality and language availability depend on voices installed on the OPPO A7. No conversational AI API is included in this foundation phase.

The CI workflow is a separate file and builds in the `android/` directory. Existing F4 and other workflows are intentionally unchanged.
