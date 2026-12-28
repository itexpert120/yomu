# Open Reader

A native Android EPUB reader, built with Kotlin and Jetpack Compose for phones and tablets. The book fills the screen; everything else waits until you ask for it.

## What it does

- **Read:** pages that curl, slide or scroll, two pages side by side on a wide screen, six page themes plus your own, five reading fonts plus any from Google Fonts, and control over spacing, margins and alignment.
- **Find your place:** contents with read marks, bookmarks, search in the book, printed page numbers where the book has them, and a way back after every jump.
- **Understand:** dictionary, Wikipedia, your device's translation app, footnotes in place, and full-screen pictures.
- **Annotate:** highlights in four styles with notes; export to Markdown, HTML or JSON.
- **Keep a library:** collections, reading status, search and sorting. Open or share an EPUB from any app to add it.
- **Look back:** the books and hours of your year, every day you read, and your pace.
- **Sync, if you want it:** no account, just a 12-word phrase. Everything is encrypted before it leaves the device.

Reading works offline, and there are no ads or tracking. See [PRIVACY.md](PRIVACY.md).

Not built yet: controls for reading a whole book aloud, OPDS catalogues, and formats other than EPUB. See the [roadmap](docs/roadmap.md).

## Build

You need JDK 17 and the Android SDK (platform 37.1). Use `.\gradlew.bat` in PowerShell.

```bash
./gradlew assembleDebug            # build a debug APK
./gradlew installDebug             # build and install on a connected device
./gradlew :app:compileDebugKotlin  # quick compile check
./gradlew test                     # JVM unit tests
./gradlew lint                     # Android lint
./gradlew spotlessApply            # format
```

Android 8.0 (API 26) and up. The page curl needs Android 13.

## Code

| Module | |
|---|---|
| `:app` | The app: `core`, `data`, `domain`, `feature` |
| `:reader-engine` | The reading page, built on [foliate-js](https://github.com/johnfactotum/foliate-js) |
| `:benchmark` | Benchmarks and the Baseline Profile |

It uses Hilt, Room, DataStore, Navigation Compose, Coil, Readium (to parse EPUBs) and Convex. Start with [docs/](docs/README.md); [CONTEXT.md](CONTEXT.md) explains the words used in the code. Inside the code the project is called "Yomu".
