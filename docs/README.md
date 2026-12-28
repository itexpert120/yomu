# Open Reader docs

Open Reader is a native Android EPUB reader (Kotlin, Jetpack Compose). These docs describe the app as it is in the code; ideas that aren't built live only in the [Roadmap](roadmap.md).

"Yomu" is the package, codebase and design-system name. People only ever see "Open Reader".

## Where things stand

Checked against the source on 28 December 2026.

- **Modules:** `:app`, `:reader-engine` (the foliate-js reader page, page curl, fast in-book search) and `:benchmark` (macrobenchmarks, Baseline Profile generator).
- **Toolchain:** Java 17 with core-library desugaring, `minSdk 26`, `compileSdk`/`targetSdk 37`. Versions are in `gradle/libs.versions.toml`.
- **Reader engine:** foliate-js in a WebView, behind `core/reader`. Readium only parses EPUBs: metadata, covers, contents and chapter sizes.
- **Storage:** Room v21 with additive migrations from v1, and Preferences DataStore.
- **Look:** Stack, Open Reader's own design system: neutral greys and ink, colour only from covers and reading themes. Material 3 is used underneath for behaviour.
- **Network:** the dictionary, Wikipedia, Google Fonts, and optional end-to-end-encrypted sync. Reading works offline.

Not built: a screen for whole-book read-aloud (its player and service exist), OPDS catalogues, and formats other than EPUB. See the [Roadmap](roadmap.md).

## The documents

| Document | What it is for |
|---|---|
| [UI rules](design/ui-rules.md) | The rules every screen is designed against. Read before changing any UI. |
| [Design language](design-language.md) | Stack: colours, type, shapes, motion, and which primitive to use. |
| [Reader feature spec](reader-feature-spec.md) | What the reader, library and book pages do. |
| [App architecture](app-architecture.md) | Layers, the reader engine boundary, who owns what, reliability rules. |
| [Data model](data-model.md) | Room tables, migrations, preferences, deletion. |
| [Sync](sync.md) | The sync phrase, encryption, records and conflict rules. |
| [Navigation and motion](navigation-motion-plan.md) | Back behaviour and how screens move. |
| [Android build patterns](android-build-patterns.md) | Gradle, Compose, DI and testing conventions. |
| [Library research](library-research.md) | Why each library was chosen. |
| [Reader benchmarks](reader-benchmarks.md) | Running the benchmarks and the Baseline Profile. |
| [Play Store checklist](play-store-release-checklist.md) | Before each upload. |
| [Roadmap](roadmap.md) | Done, and not done. |
| [To do](todo.md) | What to do next, in order. |

`CLAUDE.md` at the repository root holds the finest implementation detail, and `CONTEXT.md` the product's vocabulary.
