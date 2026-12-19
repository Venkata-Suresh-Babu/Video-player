# Android video library and player

This Kotlin application organises videos stored on an Android device. Users can browse folders, select a video and resume playback. The interface uses Jetpack Compose, with Room for local data and DataStore for preferences.

[Library screen](app/src/main/java/com/example/ui/library/HomeScreen.kt) · [Player screen](app/src/main/java/com/example/ui/player/PlayerScreen.kt) · [Playback tests](app/src/test/java/com/example/ResumePlaybackRobolectricTest.kt)

## Project layout

- [Media scanner](app/src/main/java/com/example/data/media/MediaScanner.kt) discovers local videos.
- [Video repository](app/src/main/java/com/example/data/repository/VideoRepository.kt) connects the library to stored video data.
- [Player state](app/src/main/java/com/example/ui/player/PlayerViewModel.kt) manages playback state.

## Local build requirements

Open the root project in Android Studio. The [app configuration](app/build.gradle.kts) sets a minimum Android API level of 26 and uses compile SDK 36.1. The checkout lacks the Gradle wrapper JAR and the root `debug.keystore` referenced by the debug signing configuration. Restore the matching Gradle wrapper and configure a local debug key before building.

For a playback check, use a device or emulator with a sample video. Start playback, leave the player and reopen the same file to check the resume position.
