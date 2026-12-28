# Roadmap

What has been built, phase by phase, and what hasn't. The goals and deliverables are kept as they were first written; each **Status** says what is true now.

**Overall status (28 December 2026):** Phases 0 to 7 and 13 are complete. Phases 8, 9 and 11 are mostly done. Phase 10 hasn't been started, apart from its statistics. Several of phase 12's options are built, sync among them.

**Known gaps**

- Read aloud speaks with the device's own voices, or natural ones downloaded to it (English only, on recent 64-bit phones). No online voices.

## Phase 0: Project Baseline

Goal:

- Clean up the default template into a named Yomu app shell.

Deliverables:

- Package structure created.
- Default Material sample screen removed.
- Custom `YomuTheme` placeholder created.
- Fake data source added.
- Basic previews added.

Acceptance criteria:

- App launches to a Yomu-branded shell.
- No default Android greeting/template UI remains.

**Status: Complete.** Default template removed. Custom `YomuDesignTheme` with tokens, surfaces, controls, and cards is in place. Library screen with fake data launches. DevGallery activity for component validation.

## Phase 1: Design System Prototype

Goal:

- Establish the custom visual language before real EPUB work.

Deliverables:

- Foundation tokens.
- Surface primitives.
- Control primitives.
- Reader primitives.
- Library primitives.
- Phone and tablet previews.

Acceptance criteria:

- Reader mock does not look Material/default Android.
- Library mock has a strong custom identity.
- Tablet preview uses extra space intentionally.

**Status: Complete.** Foundation tokens (colors, typography, spacing, radius), surface primitives, control primitives (YomuButton, YomuChip, YomuSegmentedControl, YomuTogglePill, YomuColorSwatch, YomuColorPicker), cards (YomuCard, YomuSettingGroup), scaffold/header (YomuScreenHeader), and the bottom sheet are implemented and used across the real library, book-details, reader, settings, and about screens — not just previews.

## Phase 2: Static Reader Mock

Goal:

- Validate reader UI, controls, themes, and settings using fake chapter text.

Deliverables:

- Fake paged reader.
- Fake scrolled reader.
- Reader chrome toggle.
- TOC panel.
- Progress scrubber.
- Appearance Studio panel.
- Theme presets applied to fake content.

Acceptance criteria:

- Paged/scrolled mock modes can be switched.
- Font/theme/page/status settings visibly affect fake reader.
- Reader chrome motion feels clean and non-intrusive.

**Status: Superseded — done with the real engine.** Rather than a fake reader, the reader was built directly on Readium (Phase 6). Paged/scrolled modes switch, font/theme/brightness/chrome settings visibly affect real content, and the custom chrome is in place.

## Phase 3: Static Library Mock

Goal:

- Validate library browsing, grouping, search, and book detail structure.

Deliverables:

- Fake book grid/list.
- Adjustable grid columns.
- Cover crop/fit control.
- Search command surface.
- Sort/group controls.
- Author/series/group sections.
- Book details panel/screen.

Acceptance criteria:

- Library feels closer to a polished media app than a file picker.
- Tablet layout has its places along the top (no sidebar), full-width content, and an optional book pane.

**Status: Complete (real data).** Home with the books in progress; the Library page with four views, search, sort (Recent, Title, Author, Series, Least read), automatic or fixed columns, selection and collections; and Book details as a page of its own.

## Phase 4: Settings And Theme Model

Goal:

- Build real settings models and persistence before connecting EPUB engine.

Deliverables:

- Reader settings Kotlin models.
- Theme preset models.
- Settings resolver.
- DataStore or fake repository persistence.
- Custom theme editing UI scaffold.

Acceptance criteria:

- Settings resolution supports global, theme, book, mode, and session layers.
- UI can show inactive/unsupported setting states.

**Status: Complete (simplified layering).** `ReaderSettings` (+ `ReaderLayout`/`ReaderThemeMode`/`ReaderFont`), `LibraryPreferences`, and app theme models exist. Reader settings resolve as global default (DataStore) ⊕ per-book override (Room `reader_settings`), per-book-on-edit. There are six built-in reading themes plus saved ones. The app itself is neutral in Light, Dark and pure black; the accent and dynamic colour options were removed. The planned stack of layers was dropped on purpose: a book's settings replace the defaults.

## Phase 5: Data Layer And Import

Goal:

- Create the local library database and import pipeline.

Deliverables:

- Room schema.
- Repositories.
- SAF import.
- File copy to app-private storage.
- Duplicate hash check.
- Cover/metadata extraction spike.

Acceptance criteria:

- User can import an EPUB file into local library storage.
- Imported book appears in library with metadata/cover if available.
- Duplicate imports are detected.

**Status: Complete.** Room schema with migrations and schema export; `RoomBookRepository`; SAF multi-file import via `domain/imports/ImportBooksUseCase` copying into app-private storage with sha256 dedup; cover/metadata extraction through Readium; covers rendered with Coil.

## Phase 6: Readium Integration Spike

Goal:

- Prove Readium works with the architecture and custom UI.

Deliverables:

- Readium dependencies added.
- `ReaderEngine` interface.
- Readium implementation.
- Compose reader host for `EpubNavigatorFragment`.
- Open imported EPUB.
- Observe and persist current locator.
- Restore last locator.
- Basic TOC navigation.
- Basic progression seek.

Acceptance criteria:

- Real EPUB opens inside Yomu reader screen.
- Yomu chrome remains custom and Compose-owned.
- Progress persists after closing/reopening.
- TOC navigation works.

**Status: Complete, and since replaced.** The `ReaderEngine` and `ReaderSession` interfaces let foliate-js take over. Readium's reader was removed in December 2026; its parser remains, for metadata, covers, contents and chapter sizes.

## Phase 7: Core Reader Features

Goal:

- Make the reader useful for daily reading.

Deliverables:

- Bookmarks.
- Highlights.
- In-book search.
- Font settings mapped to engine preferences.
- Theme settings mapped to engine preferences.
- Scrolled/paged mode support.
- Header/footer status options.

Acceptance criteria:

- User can read, bookmark, highlight, resume, search, and customize appearance.
- Settings persist correctly.

**Status: Complete.** Bookmarks, highlights with styles and notes, search, contents, themes, fonts, paged and scrolled reading. The header and footer options were removed: the page shows only the chapter and the page number.

## Phase 8: Advanced Layout And Themes

Goal:

- Deliver the deep customization that differentiates Yomu.

Deliverables:

- Paragraph margin.
- Line spacing.
- Word spacing.
- Letter spacing.
- Text indent.
- Full justification.
- Hyphenation.
- Margins.
- Column gap/count/width/height.
- Background patterns/images.
- Image inversion in dark mode.
- Custom themes.
- Custom fonts.

Acceptance criteria:

- Advanced settings are organized and understandable.
- Unsupported settings show clear inactive state.
- Tablet multi-column reading is comfortable.

**Status: Mostly complete.** Done: custom themes, bundled fonts each tuned in size, line height and weight, Google fonts, line height, margins, paragraph spacing, alignment and justification, automatic hyphenation, two pages in landscape, and line art adapted to dark pages. Not built: word and letter spacing, text indent, a weight of the reader's own, fonts from the reader's own files, and background images.

## Phase 9: Library Management Depth

Goal:

- Make the library powerful for large collections.

Deliverables:

- Nested groups.
- Author grouping.
- Series grouping.
- Bulk group assignment.
- Sort/filter polish.
- Metadata editing later.
- Optional Room FTS indexing.

Acceptance criteria:

- User can manage a large local EPUB collection without feeling like they are managing files manually.

**Status: Mostly complete.** Done: sort (by series too), search, bulk actions, metadata editing, series names and numbers, and synced collections with On hold and Dropped. Author grouping was replaced by collections. A series of two books or more is a row in the library. Not built: nested groups, folder import, and Room FTS.

## Phase 10: Advanced Reading Modes

Goal:

- Add differentiated reader modes after normal reading is excellent.

Deliverables:

- Paragraph mode.
- Speed reading mode.
- Mode-specific settings.
- Locator synchronization.
- Reading statistics improvements. (Done: the year, every day read, a day / week / month at a time, pages and pace.)

Acceptance criteria:

- Paragraph/speed modes are reliable and resumable.
- Switching modes does not lose reading position.

**Status: Not started**, except the statistics.

## Phase 11: Performance And Polish

Goal:

- Make the app feel fast and premium.

Deliverables:

- Macrobenchmarks.
- Baseline profiles.
- Large library test fixture.
- Large EPUB test fixture.
- Animation tuning.
- Startup optimization.
- Reader open latency optimization.

Acceptance criteria:

- Library scrolling is smooth.
- Reader opens quickly enough for daily use.
- Settings/theme changes do not visibly jank.

**Status: Mostly complete.** Books are prepared before they are tapped, contents and chapter sizes are cached, and a Baseline Profile is checked in (`app/src/release/generated/baselineProfiles`). `:benchmark` covers opening a book and the library. Not done: measuring on real reference devices.

## Phase 12: Optional Expansion

| | |
|---|---|
| Sync | Built: a 12-word phrase, end-to-end encrypted. See [Sync](sync.md). |
| Notes and export | Built: notes on highlights; Markdown, HTML and JSON export; JSON and Calibre import. |
| Reading statistics | Built. Goals are not. |
| Read aloud | Selections, and the whole book with a full-screen player. The device's own voices, or 42 downloaded natural ones (Phonon, English). |
| OPDS catalogues | Not built |
| PDF, audiobooks | Not built |
| Settings export and import | Not built; sync covers most of it |
| LCP DRM | Not built |

## Ideas from Kobalt (not decided)

[Kobalt](https://github.com/nicoverbruggen/kobalt) is an open-source EPUB reader for e-ink devices. Compared on 28 December 2026, these are the parts worth considering. None is planned until chosen.

1. Turn pages with volume keys, page-turner remotes and keyboards. **Built.**
2. Let a book finish at the end of the story, not its last file. **Built.**
3. Read series and volume number at import, and sort by them. **Built.**
4. Voices for dialogue in read aloud.
5. Fonts from the reader's own files, and importing a folder.
6. An offline dictionary (**built**: Wiktionary, a download per language), and a list of looked-up words.
7. Search only up to the current page, and whole-word search.
8. Even out books whose own text size is unusually large or small.
9. Brightness by sliding along the page's edge, and a warmer screen at night.

Its own source is MIT, but its rendering engine is GPL and the combined app AGPL. Take ideas, not engine code.

## Phase 14: Floating Navigation and Back

**Status: Built, not fully checked on devices.** Five tuned reading fonts and new page colours; floating sheets with two heights; a back gesture that shrinks the page in place; floating tabs with search beside them; titles that shrink with the scroll. Not yet done: menus following a back gesture under the finger (they close towards their button on release).

## Phase 13: Mihon-Inspired Tablet Adaptation

**Status: Complete, then redesigned.** Tablets now follow Apple Books on iPad: places along the top, a book beside the library in landscape, Settings and Statistics in two columns from 840dp, and sheets at the side.
