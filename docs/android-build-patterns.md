# Android Build Patterns

Conventions for building Open Reader: Gradle, Compose, DI, data and tests.

## Implementation status (current)

- Modules: `:app`, `:reader-engine`, `:benchmark`. Java 17 with core-library desugaring; `minSdk 26`, `compileSdk 37.1`, `targetSdk 37`.
- **Versions live only in `gradle/libs.versions.toml`**, used as `libs.*`. This document doesn't repeat them.
- Hilt is set to `enableAggregatingTask = false`, so KSP reads Kotlin's metadata instead of Hilt's older javac aggregator.
- Room exports its schemas to `app/schemas`.
- The theme parent is `Theme.AppCompat.DayNight.NoActionBar`, because the Readium fallback is hosted as a fragment.
- Spotless with ktlint formats the code: `./gradlew spotlessApply`.
- Release and benchmark builds are minified. A Baseline Profile is checked in.
- Import runs inside the app. WorkManager and Paging aren't used.

## Build Philosophy

- Use Gradle version catalogs for all external dependency versions.
- Keep dependency declarations grouped by capability.
- Prefer KSP over kapt where supported.
- Do not create many Gradle modules until package boundaries are stable.
- Keep design system compile dependencies minimal.
- Treat the reader engine adapter as replaceable.
- Add benchmark/profile tooling after the UI prototype starts to stabilize.

## Packages Inside `:app`

Boundaries inside the module are kept by package:

```text
app/src/main/java/com/itexpert120/yomu/
|-- app/
|-- core/
|-- data/
|-- domain/
`-- feature/
```

Rules:

- `feature/*` can depend on `core/designsystem`, `core/model`, and ViewModels/use cases.
- `core/designsystem` cannot depend on feature packages.
- `data/reader/readium` is the only package allowed to import Readium, and `data/reader/foliate` the only one to use the foliate page.
- `core/database` is the only package that defines Room DAOs and entities.
- Only repositories in `data` read or write DataStore; the store itself is `core/datastore`.

## If `:app` Is Ever Split

Not planned. If it happens, use feature and layer modules together:

```text
:app
:core:common
:core:model
:core:designsystem
:core:ui
:core:database
:core:datastore
:core:storage
:core:reader-api
:data:books
:data:import
:data:reader-readium
:data:settings
:data:themes
:domain:books
:domain:reader
:domain:settings
:feature:library
:feature:reader
:feature:appearance
:feature:settings
:feature:bookdetails
:benchmark
```

Module dependency examples:

```text
:feature:reader -> :core:designsystem
:feature:reader -> :core:reader-api
:feature:reader -> :domain:reader
:data:reader-readium -> :core:reader-api
:data:reader-readium -> Readium libraries
:app -> all feature modules
```

Avoid:

- Feature modules depending on other feature modules directly.
- Design system depending on app/data/domain.
- Readium imports outside `data:reader-readium` or current single-module equivalent.

## Compose Patterns

Use:

- Stateless composables where practical.
- State holders/ViewModels for screen state.
- Preview parameter providers for design iteration.
- Custom primitives from `core/designsystem`.
- `LazyVerticalGrid`/adaptive grid for library views.
- Custom layouts only when needed for reader/page behavior.

Avoid:

- Passing repositories into composables.
- Running import/database work from composables.
- Reading DataStore directly from composables.
- Calling Readium APIs directly from arbitrary UI components.
- Raw Material components where `core/designsystem` has a primitive.

## Reader Interop Pattern

Both engines show their page as a fragment in one `FragmentContainerView`. `ReaderNavigatorHost` is a thin composable around it, and `ReaderNavigator.host()` owns the whole transaction. It shows the page and nothing else: menus, sheets, settings and saving belong to the reader's own layers. See [App architecture](app-architecture.md).

## Hilt Pattern

Modules in `app/di/`: `CoroutineModule`, `DatabaseModule`, `DataStoreModule`, `ReaderModule` (binds `ReaderEngine` to `SwitchingReaderEngine`), `ReadAloudModule` and `RepositoryModule`.

Guidelines:

- Inject dispatchers for testability.
- Keep Hilt annotations out of pure model/design classes.
- Prefer constructor injection.
- Use fake repositories/engines in tests.

## Data Persistence Pattern

Room:

- Structured and relational data.
- Books, contents, progress, annotations, collections, reading time, sync.
- Every schema change needs a migration. See the [Data model](data-model.md).

DataStore:

- App-level preferences.
- The reading defaults.
- Last library display preference.
- Do not use for relational library data.

Files:

- EPUBs in app-private file storage.
- Covers in app-private storage.
- Installed fonts in app-private storage.

## Import Pattern

1. User selects file with SAF.
2. App opens URI stream.
3. App copies EPUB into app-private storage.
4. App computes hash.
5. App checks duplicate hash.
6. App reads metadata, cover and contents in one pass.
7. App writes the book in one Room transaction.

Do not rely on raw filesystem paths from external storage.

## Reader Settings Pattern

`ReaderSettings` is one class owned by the app. Each engine maps it to its own form, so no engine option is ever stored. When adding a field:

1. Give it a default, so older stored settings still load.
2. Declare it synced or device-local in `ReaderSettingsSync`; a test fails otherwise.
3. Map it in both engines, or accept that the fallback ignores it.
4. Put its control in `ReaderSettingsControls`, which the reader and Reading defaults share.

## Testing Pattern

Unit test packages:

```text
src/test/java/.../domain
src/test/java/.../data
src/test/java/.../core
```

Android test packages:

```text
src/androidTest/java/.../database
src/androidTest/java/.../reader
src/androidTest/java/.../feature
```

Prefer a small interface with an in-memory version (`InMemorySyncTransport`, `InMemoryPublicationStore`) to mocks.

Test priorities:

- Settings resolution before UI wiring.
- Import duplicate detection before bulk import.
- Room migrations before shipping any schema update.
- Reader state restoration before advanced reader settings.

## Performance Pattern

Critical performance paths:

- App startup.
- Library grid scrolling.
- Book open time.
- Reader pagination/navigation latency.
- Settings panel animation.
- Theme changes.
- Search/indexing.

`:benchmark` measures opening a book and the library, using EPUBs it generates. See [Reader benchmarks](reader-benchmarks.md).

## Code Style Rules

- Keep composables small and named by product role, not implementation widget.
- Prefer immutable data classes for UI state.
- Use explicit event names.
- Keep use cases single-purpose.
- Keep repositories free of UI models.
- Keep mapping functions close to boundaries.
- Add comments only for non-obvious behavior.

