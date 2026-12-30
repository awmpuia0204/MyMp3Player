# Flowie's MP3

A lightweight, 100% offline local MP3 & audio player for Android 12+ built with Kotlin, Jetpack Compose, and AndroidX Media3 (ExoPlayer)—designed around a pure monochrome Black & White Liquid Glass aesthetic and 120Hz smoothness.

## Features

- Pure Monochrome Liquid Glass UI: Custom AGSL RuntimeShader optical refraction with light blur, System / Dark / Light theme toggling, and subtle red/pink accents for favorites and delete actions.
- 120Hz Ready: Automatically requests the highest supported display refresh rate on launch.
- Smart Local Library: Instant search, sorting (Name, Date, Size, etc.), and an optional toggle to include all device audio files.
- Playlists & Favorites: Create, rename, and delete custom playlists with custom cover art, bulk-add tracks, and manage Liked Songs.
- Full Playback Controls: Shuffle, repeat (Off / All / One), variable playback speed, background playback via MediaSessionService, session resume, and CBR fallback seeking for unindexed .aac/.mp3 files.
- Built-in File Management: Long-press to share, rename, view file info, or multi-select tracks for batch playlist actions and native Android MediaStore deletion.

## Tech Stack

- Language: Kotlin
- UI: Jetpack Compose (Material 3) + AGSL Shaders
- Audio Engine: AndroidX Media3 (ExoPlayer & MediaSession)
- Target: Android 12+ (API 31+)
- CI/CD: GitHub Actions (automated debug APK builds)

## Installation

1. Go to the Actions tab (or Releases) and download the latest APK artifact.
2. Install the APK on your Android 12+ device.
3. Grant Music & Audio (and Notifications) permissions on first launch.

## Permissions

- READ_MEDIA_AUDIO / READ_EXTERNAL_STORAGE — Scan and play local audio files.
- FOREGROUND_SERVICE & FOREGROUND_SERVICE_MEDIA_PLAYBACK — Keep music playing in the background.
- POST_NOTIFICATIONS — Display media playback controls.
