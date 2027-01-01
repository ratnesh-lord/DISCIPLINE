# DISCIPLINE

A private, offline self-improvement app with six home-screen widgets, made for Nothing Phone (2a).
No ads, no accounts, no tracking, no internet permission.

## Get the APK (no computer needed)

1. Each push to `main` starts **Actions → Build APK**. It takes several minutes.
2. When it is green, open **Releases** on this repository.
3. On the phone, download `DISCIPLINE-debug.apk` (or the smaller `DISCIPLINE-release.apk`).

## Build on a computer

Open the folder in Android Studio (JDK 17), or run:

    ./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
    ./gradlew assembleRelease    # app/build/outputs/apk/release/app-release.apk
    ./gradlew testDebugUnitTest  # logic tests

## Install

1. Open the downloaded APK from Files.
2. Allow **Install unknown apps** for the app you opened it with.
3. Open DISCIPLINE and allow notifications.
4. Settings → Apps → DISCIPLINE → battery: choose **Unrestricted** so timers and reminders are not delayed.

A later APK installs over the old one and keeps your data. Back up first anyway (More → Settings).
Uninstalling deletes all data.

## Widgets

Add: long-press an empty part of the home screen → **Widgets** → **DISCIPLINE** → drag one out.
Or use **More → Widget gallery → Add to home screen**.
Resize: long-press the widget, release, then drag the handles.

| Widget | Tap actions |
|---|---|
| NoFap streak | Opens Streak |
| Dashboard | Opens Home |
| Focus timer | Start 25 or 50 min, pause, resume, stop |
| Meditation | Starts 5-minute breathing in the app |
| Daily habits | Ticks a habit without opening the app |
| Motivation | New quote |

Streak days and hours refresh about every 30 to 60 minutes; the focus countdown ticks every second.

## Signing keys

`signing/personal-debug.keystore` (password `android`) is committed so that every build installs as an update.
Anyone who can see this repository can sign with it, so keep the repository private.

To use your own release key, create `keystore.properties` in the project root (it is git-ignored):

    storeFile=signing/release.jks
    storePassword=...
    keyAlias=discipline
    keyPassword=...

Switching keys means uninstalling first, so back up before you do.

## Notes

- One timer runs at a time. Starting a new one saves the old one.
- The ambient sounds are synthesised by `tools/make_sounds.py`.
- Spoken guidance uses the phone's text-to-speech voice. Offline use needs an installed voice.
