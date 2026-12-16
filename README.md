# ترنّم (Tarannum) — YouTube Music for Android

Native Kotlin/Compose client for YouTube Music, in the سكون / شوف design language: dark, floating,
small type, inset grouped lists, a floating bottom bar and a mini player.

First version: search, play a track, a mini player that keeps playing while you browse, and in-app
updates from GitHub Releases. No downloads, no lyrics, no Spotify import.

## How it talks to YouTube Music

Nothing is ported from ytm-rs (GPL-3.0); this is an independent Kotlin client that calls the same
public InnerTube endpoints the site calls.

- **Reading** — `POST https://music.youtube.com/youtubei/v1/search` as the `WEB_REMIX` client
  (`X-YouTube-Client-Name: 67`), anonymous, with the visitor ID and client version read from the
  front page and a `SOCS=CAISAiAD` consent cookie. `params=EgWKAQIIAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D`
  narrows the answer to songs.
- **Playing** — `POST https://www.youtube.com/youtubei/v1/player` as a client that still answers
  with plain, unciphered stream URLs (visionOS first, then Android VR, then iOS producer), so no
  signature deobfuscation and no PO token. Audio is picked as itag 140 (AAC) first, then 251
  (Opus), then 139, and the HLS manifest is the last resort.

Both live in `app/src/main/java/com/youssef/tarannum/InnerTube.kt`.

## Build

```
./gradlew testReleaseUnitTest
./gradlew :app:lintRelease
./gradlew assembleRelease   # needs RELEASE_KEYSTORE_PATH and the three signing values
```

Group A toolchain: AGP 8.7.3, Gradle 8.9, JDK 17, compileSdk 35, minSdk 26.

## Updating

`Update.kt` reads `https://api.github.com/repos/f0uri/tarannum/releases/latest`, compares the tag
with the installed version name, and shows a small green row with a تحديث button when it is newer.
The APK downloads into the cache and is handed to the system installer.

The repository name and the app name are the two constants to change if the name changes
(`Update.REPO`, `app_name` in `res/values/strings.xml`, and `applicationId`/`namespace` in
`app/build.gradle.kts`).
