# Third-party notices

These terms apply to the named third-party components.

| Component | Notice |
| --- | --- |
| Google Sans | [SIL Open Font License](android/app/src/main/assets/fonts/GoogleSans-OFL.txt) |
| JetBrains Mono | [SIL Open Font License](android/app/src/main/assets/fonts/JetBrainsMono-OFL.txt) |
| Lexend | [SIL Open Font License](android/app/src/main/assets/fonts/Lexend-OFL.txt) |
| Plus Jakarta Sans | [SIL Open Font License](android/app/src/main/assets/fonts/PlusJakartaSans-OFL.txt) |
| Roboto | [SIL Open Font License](android/app/src/main/assets/fonts/Roboto-OFL.txt) |
| Hugeicons | [MIT notice](android/app/src/main/assets/licenses/hugeicons.txt) |
| Kyant Backdrop and Shapes | [Apache License 2.0](android/app/src/main/assets/licenses/Kyant-Backdrop-LICENSE.txt) |
| Coil, Haze, Swipe, OkHttp, and ZXing | [Apache License 2.0](https://apache.org/licenses/LICENSE-2.0.html) |
| jsoup | [MIT notice](https://jsoup.org/license) |

The dependency declarations and their pinned versions are in the [Gradle build](android/app/build.gradle.kts) and [version catalog](android/gradle/libs.versions.toml). The app uses AndroidX and Compose, Kotlin and kotlinx libraries, Hilt, Room, DataStore, WorkManager, Coil, Haze, Swipe, OkHttp, jsoup, ZXing, and Google Play services location. These dependencies and their transitive dependencies are governed by their respective upstream terms. Use `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` from `android/` to review the resolved runtime dependency tree when preparing a binary release.
