<div align="center">
<img width="1200" height="475" alt="GHBanner" src="https://ai.google.dev/static/site-assets/images/share-ais-513315318.png" />
</div>

# Glitch OS

Android app built with Kotlin and Jetpack Compose.

## Requirements

- JDK 17 or newer
- Android SDK with Android API 36 / extension level 36.1 and Build Tools 36.0.0
- Android platform tools for installing APKs with `adb`

Open the repository root in Android Studio, or install the SDK components from the command line:

```sh
sdkmanager "platform-tools" "platforms;android-36" "build-tools;36.0.0" "cmake;3.22.1" "ndk;28.2.13676358"
```

Set `ANDROID_HOME` or `ANDROID_SDK_ROOT` to the SDK directory. Android Studio can also create the ignored `local.properties` file automatically.

## Build a debug APK

The checked-in Gradle Wrapper downloads and runs the pinned Gradle version; a system Gradle installation is not needed.

```sh
./gradlew assembleDebug
```

APK output:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Glitch OS AI chat

The creator assistant identifies itself as **Glitch OS AI**, answers common
identity questions directly, and receives app feature context plus recent chat
messages when requesting a provider response. NoTrack may provide chat responses,
but it is a backend service—not the assistant's identity. Video creation is a
separate composer action; video options are available from the settings icon.

## Location testing tool

The **Location** tool opens a full-screen OpenStreetMap picker. Tap the map to
choose a point, use the location button to center on the device's current fix,
then choose **Drive to location**. The drive follows road geometry from the
public OSRM routing service, so an internet connection is required and the
start/end coordinates are sent to that service. Choose 20, 100, or 250 km/h.
**Stop drive and hold location** freezes the mock location at the last point;
it remains set until **Reset mock location** removes the Android test provider.
If Developer options are not enabled, the setup button opens device information
so you can enable them by tapping **Build number** seven times. Then select
**Glitch OS** under **Developer options → Select mock location app**. Android
requires this manual selection and exposes mock locations as mock data; this
feature does not hide that status or bypass other apps' checks. Grant precise
location permission when Android prompts for it.

## Glitch Tube and recovery

**Glitch Tube** is a local music player. Songs selected from the device are
indexed in the Room database on that device and can be filtered by album/artist
category or Favorites. Tapping a song starts a queue from that category; next
and previous tracks work in the player and notification. Audio continues in a
media-playback foreground service when the screen is closed. The app does not
download songs or extract media from websites.

**Recover files** scans a raw disk image explicitly selected by the user and
writes PhotoRec matches to a separate output folder. Android does not allow this
app to scan protected internal storage directly. PhotoRec cannot always
distinguish deleted file signatures from files still present in the selected
image; the scan is read-only and does not change the source.

## Music Tube

**Music Tube** recommends audio tracks from Internet Archive based on music
language and genres chosen on first launch. Choices are saved on-device.
Search by track or artist, play a stream, and keep scrolling for more. Its
download action only accepts tracks whose catalog metadata identifies them as
Creative Commons Attribution 4.0 (CC BY 4.0); downloaded tracks are added to
the local Glitch Tube library. Give the listed artist credit when reusing or
sharing a downloaded track. Search and playback require an internet connection.

## Creator and utility tools

**Creator & Image Studio** processes selected images locally in batches of up
to 20. It can resize and re-encode JPEG, PNG, or WebP images, create 16:9,
1:1, or 9:16 thumbnails, and add configurable text overlays. The output folder
is chosen by the user; source images are left unchanged and re-encoding removes
EXIF metadata.

**PDF & Document Studio** creates PDFs from selected images or merges selected
PDFs in the chosen order. Page size, orientation, margins, fit/crop, grayscale,
and numbering are configurable. Merged PDF pages are rasterized, so selectable
text and links are not retained; each output is limited to 200 pages.

**QR & Link Tools** creates QR codes for text, web links, email, phone, and
Wi-Fi details with configurable colors and error correction. It can scan a QR
code from a user-selected image (not a live camera stream). Decoded links are
never opened automatically; the user reviews and explicitly chooses whether
to open them. Link labels are warnings only, not a guarantee of trust.

The **Utility toolkit** adds video trimming/resizing, audio extraction, timed
caption authoring and SRT export, common photo metadata review/removal, selected
folder storage scans, and an on-demand network connectivity check. The
**Privacy & Permissions** dashboard displays Android permission and special
access state and provides shortcuts to Android's own controls. File tools use
user-selected inputs and output locations; network diagnostics make an explicit
connectivity probe when requested.

## GPS Camera and Voice Recorder

**GPS Camera** requests camera and location permission only when opened. Its
photo/video overlay can show individually selected latitude, longitude, complete
address (when Android's geocoder can resolve one), date, time, altitude, GPS
accuracy, and an optional note. Selected details are burned into photos and
videos; photos also retain the device's real GPS coordinates in EXIF. Mock
location fixes are rejected, and no sample coordinates are used. Video audio
permission is requested only when recording; videos can be recorded silently if
it is declined. Photos and videos are saved in the app-private
`Pictures/GlitchGPSCamera` folder and can be reviewed in the in-app gallery.

**Voice Recorder** is a user-started microphone recorder, not a phone-call
recorder. It shows an on-screen recording state, reminds users to obtain
everyone's consent, and saves, lists, plays, and deletes files in the separate
app-private `Music/GlitchVoiceRecordings` folder. It does not record calls or
run as a background call-monitoring service; an active recording is stopped
when the app goes to the background.

**Secure Capture & Vault** requires a 6–12 digit PIN before opening its camera
or encrypted media locker. Photos and videos captured from its visible preview
are encrypted with AES-GCM using an Android Keystore key; PIN checks are
salted and rate-limited. Camera, flash, lens, video quality, and optional
microphone use can be managed in its settings. A pinned launcher shortcut
opens the PIN-protected screen but does not capture automatically. Recording
stops and the vault locks when the app backgrounds; this feature does not
silently record in the background. Exported copies are outside the encrypted
vault, and forgetting the PIN means the vault cannot be opened.

Map tiles come from the public OpenStreetMap tile service and include visible
attribution. Its tile service is best-effort, not an unlimited or SLA-backed API.
See the [OpenStreetMap tile usage policy](https://operations.osmfoundation.org/policies/tiles/).
The open-source [GPS Locator](https://github.com/0xfnzero/gps-locator) project
was consulted as a design reference; its code is not included in this app.

Install on a connected device:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Run unit tests:

```sh
./gradlew testDebugUnitTest
```

Build and test together:

```sh
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is signed with Android's standard local debug key. The app does not require sign-in, Firebase configuration, or a stored API key. Video generation uses the configured video service or the app's available on-device tools.

## Build a release APK

For a signed release APK, provide a private upload keystore and credentials through environment variables. Do not commit the keystore or passwords:

```sh
export KEYSTORE_PATH=/secure/path/upload-key.jks
export STORE_PASSWORD='...'
export KEY_ALIAS='upload'
export KEY_PASSWORD='...'
./gradlew assembleRelease
```

Without all four values, Gradle builds an **unsigned** release APK that cannot be installed or distributed until it is signed. Release output is under `app/build/outputs/apk/release/`.

## Continuous integration

GitHub Actions runs unit tests and builds both debug and release APKs on pushes, pull requests, and manual dispatch. It uploads separate debug and release artifacts. The release artifact is unsigned unless signing secrets are configured.
