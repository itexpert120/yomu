# App Architecture

How the code is laid out, who owns what, and the rules that keep reading reliable. `CLAUDE.md` has the finer detail of each part.

## Modules

- `:app`: the whole app.
- `:reader-engine`: the foliate-js page in a WebView, the page curl, in-book search over the raw files, and the text-selection menu.
- `:benchmark`: macrobenchmarks and the Baseline Profile generator.

## Layers

```text
com.itexpert120.yomu
├── app/          shell: theme, navigation, DI modules, launcher shortcuts, DevGallery
├── core/         designsystem, model, database, datastore, storage, reader (engine interfaces)
├── data/         books, reader, settings, highlights, bookmarks, annotations, collections,
│                 stats, sync, fonts, dictionary, encyclopedia, readaloud, diagnostics
├── domain/       imports
└── feature/      library, bookdetails, bookedit, reader, contents, collections, annotations,
                  stats, settings, sync, about
```

- `feature` depends on `data`, `domain` and `core`, through ViewModels.
- `core/designsystem` depends on no feature.
- Only `data/reader/readium` imports Readium. Only `data/reader/foliate` uses the foliate page.
- Composables never touch a repository, Room, DataStore or an engine.

## Screens

Each feature is a **Route** (stateful, has the ViewModel) around a **Screen** (stateless, takes state and `On*` callbacks). State is collected with the lifecycle, and heavy state is built off the main thread.

The reader is the exception to callbacks: every event is a member of the sealed `ReaderAction`. `ReaderViewModel.onAction` runs the pure `reduceChrome` for menus and sheets, and passes book work to `ReadingExperience`.

`ReadingExperience` owns one book while it is open: opening and retrying, position and progress, settings, search, look-up, annotations, jumps and reading time.

## Reader Engine Boundary

Everything outside `data/reader` sees only `core/reader`:

| Type | What it is |
|---|---|
| `ReaderEngine` | Opens a book; can warm up and prepare one ahead |
| `ReaderSession` | A book that is open: position, search, highlights, selections, footnotes, pictures |
| `ReaderNavigator` | The part Compose may host |
| `ReaderLocator` | A position, with chapter, pages left and printed page |
| `ReaderPublicationCache` | Contents and chapter sizes, stored with the book |
| `ReaderRenderState` | Opening or Ready |

`FoliateReaderEngine` is the only engine. Readium is used for its parser alone: `ReadiumEpubParser` reads metadata and the cover at import, and the contents and chapter sizes.

Earlier versions drew books with Readium too, so three things stay as they were:

- Contents ids, hrefs and chapter sizes come from Readium's parser. Read marks, progress and synced records are stored under them. `EpubParserGoldenTest` pins them; a change there loses reading data.
- Positions are stored in Readium's locator shape, with foliate's CFI added. Older versions that sync can read it.
- A position, bookmark or highlight without a CFI is found by the text it quotes, then by its progress.

Add a reader feature by adding it to `ReaderSession` with a default, then implementing it in `FoliateReaderEngine`. Don't reach around the boundary.

## Opening a book

1. The library or Book details asks for the likely next book ahead of time (`ReaderPreloader`).
2. A tap shows the cover moving to the middle of the page's colour.
3. The book's row, settings and stored contents load together, and the engine opens it.
4. The page is shown only once it is styled and drawn (`ReaderRenderState.Ready`).
5. Progress is saved only after that.

## Importing a book

`ImportBooksUseCase` copies the file into private storage, hashes it, stops if the hash is already in the library, reads metadata, cover and contents in one pass, and inserts the row. It runs inside the app; there is no WorkManager.

## Settings

The reading defaults are in DataStore. A book's own settings are in Room and replace the defaults entirely. See the [Data model](data-model.md).

## Reliability

These rules came from real failures. Keep them.

**Saving while reading**

- Reading time and progress go through one application-wide queue (`ReadingWriteQueue`), so they outlive the reader closing. Each write is tried three times; after that the app shows Retry.
- Each write has an id, recorded in the same transaction, so trying again can't count it twice.
- Waiting writes are only in memory. If the process dies first, they are lost.
- Reading time uses a clock that only moves forward, so changing the device's time can't alter it.

**Annotations and settings**

- Edits are written in order. A failure keeps what the reader wanted and offers Retry.
- Retrying a bookmark sets the state that was wanted; it doesn't toggle again.

**The page**

- Ready is published only once the page is styled and drawn. A timeout is an error the reader can retry, never a shortcut to Ready.
- Android can kill the WebView's process at any time. The engine rebuilds the page in the same place instead of crashing.
- `ReaderEngine.installRestoreGuard` must run before `super.onCreate`. The saved state names the fragment that held the page, and after an app update that class may be gone or renamed; without the guard, restoring it crashes.
- The reader takes over the window (bars, cutout, brightness) and puts it back exactly as it was.

**Files**

- `BookFiles` stages imports and deletions, and finishes or undoes them the next time the database opens.
- Replacing a font repairs every setting that names the old one before deleting its files.

**External opens**

- `MainActivity` is `singleTask`, so shortcuts, "Open with" and shares all reach the one instance.

## Network and privacy

Reading needs no connection. The app uses the network only for dictionary look-ups that a downloaded dictionary can't answer, downloading those dictionaries, Wikipedia, Google Fonts, and sync when it is turned on. Sync is end-to-end encrypted and runs only while the app is in front. There are no analytics; the diagnostics log leaves the device only if the reader shares it. `PRIVACY.md` must match any change here.

## Testing

- JVM tests (`./gradlew test`) cover the pure parts: reading position, contents, the reader's chrome and `ReadingExperience`, statistics, sync, annotations and theme contrast.
- Sync is tested with several simulated devices, and its wire format with golden files.
- Device tests (`connectedAndroidTest`) cover migrations, DAOs, deletion recovery and the reader's window.
- Prefer a small interface with an in-memory version, such as `SyncTransport`, to mocking.
