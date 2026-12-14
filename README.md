# Motly Android

Arabic RTL SoundCloud client for Android. Kotlin, plain Android views, Media3. Built from scratch for 1.0.0.

## What is in the app

- **Player:** artwork, seek, queue with play next / add / reorder / remove, shuffle, repeat, speed 0.5x-2.0x, sleep timer, synced lyrics (LRCLib), like, share, A-B loop and saved section bookmarks, crossfade between tracks.
- **Settings:** streaming quality (auto / 256 / 160 / 96), equalizer with presets, crossfade length, level normalization, audio cache size and clear, 6 themes, Ultra-Lite switches, update check, account and sign-out.
- **Account:** browser sign-in through the open-source Motly gateway (session encrypted with an Android Keystore key) or a manual SoundCloud token; liked tracks, playlists, uploads, following feed, artist pages with follow/unfollow, related tracks, SoundCloud play history.
- **Search:** tracks, playlists and artists, plus pasting a SoundCloud link opens that track, playlist or artist.
- **Discover:** charts with genre chips.
- No ads, no tracking, no WebView, Arabic UI with platform icons and no emoji.

## Build

Requires JDK 17 and Android SDK Platform 34.

```sh
./gradlew assembleDebug      # debug build for the emulator check
./gradlew assembleRelease    # signed release, needs the signing env vars
```

Signing reads `MOTLY_STORE_FILE`, `MOTLY_STORE_PASS`, `MOTLY_KEY_ALIAS`, `MOTLY_KEY_PASS` from the environment. No keystore or password is ever committed.

## Verification

CI (`.github/workflows/build-and-verify.yml`) runs the layout tests, then boots an Android emulator, installs the APK, walks home / search / library / settings / playing / player, captures a screenshot of each, and fails the job if any screenshot is blank.

SoundCloud is a trademark of SoundCloud Global Limited & Co. KG. This app is not affiliated with or endorsed by SoundCloud.
