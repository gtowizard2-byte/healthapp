# HealthApp build notes (phase 1)

Kotlin + Jetpack Compose, single module `app`. Phase 1 = home dashboard + step counter via Health Connect (READ_STEPS).
Never compiled yet: written in an environment without the Android SDK (dl.google.com blocked).

Needs the "HealthApp (Android build)" cloud environment (allows dl.google.com, maven.google.com, plugins.gradle.org).

To build (in a scratch copy, not on the network mount):
1. Install Android cmdline-tools, then `sdkmanager "platforms;android-36" "build-tools;36.0.0" "platform-tools"`; set ANDROID_HOME / local.properties.
2. `gradle wrapper --gradle-version 8.14.3` (Gradle 8.14.3 is at /opt/gradle), then `./gradlew assembleRelease`.
3. Library versions in build files are best guesses from mid-2026; bump to current stable if resolution fails.
4. Release is signed with the debug key so it sideloads. Output: app/build/outputs/apk/release/app-release.apk
   -> copy to /mnt/project-files/healthapp/dist/HealthApp-0.1.apk and send to Akshar with sideload steps
   (Android 16: allow "Install unknown apps" for the browser/Files app, then grant step access in the app).

## Status (2026-12-11)
- Phase 1 compiled cleanly as written (no code changes needed). APK: dist/HealthApp-0.1.apk (~47 MB, unminified).
- SDK setup that worked: cmdline-tools zip from dl.google.com, `sdkmanager "platforms;android-36" "build-tools;36.0.0"`.
- Maven Central sometimes returns 429; just re-run the build.
- Signing: release uses signing/healthapp.keystore (pw "android", alias androiddebugkey). KEEP this file: it must be the
  same key for every future APK or the phone will refuse the update. Bump versionCode each release.

## 0.2 (2026-12-11)
- Code now lives in GitHub repo gtowizard2-byte/healthapp (public). The signing key is NOT in git: it is in the
  project files at /mnt/project-files/healthapp/signing/healthapp.keystore. Copy it to signing/ before building.
- Room uses KSP (2.2.0-2.0.2). Maven Central often answers 429: just re-run the build.
- In-app updater reads latest.json (raw.githubusercontent.com) and installs releases/HealthApp-X.apk.
  To ship: bump versionCode/versionName, build, add the APK under releases/, update latest.json, push to main.
