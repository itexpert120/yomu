# Data Model

What the app stores, and where. Room holds the library and everything read or written in a book; Preferences DataStore (`yomu_prefs`) holds settings; files hold EPUBs, covers and fonts.

Room is at **schema version 21** (`core/database/YomuDatabase`). Schemas are exported to `app/schemas`.

## Tables

### `books` (BookEntity)

One row per imported book. `id` is a UUID string; `sha256` has a unique index, which is how duplicates are found and how a book is matched between devices.

- About the book: `title`, `subtitle`, `author`, `description`, `language`, `publisher`, `series`, `seriesNumber` (can be a decimal, such as 1.5)
- Its files: `coverImagePath`, `storagePath`, `originalUri`, `originalDisplayName`, `sha256`, `fileSizeBytes`
- Where the reader is: `progress` (0..1), `totalProgression`, `locatorJson`, `currentChapterId`, `syncLocatorJson` (a position that survives another screen size, for sync)
- Times: `addedAt`, `lastOpenedAt`, `startedAt`, `finishedAt` (0 = not yet)
- Set by hand: `manualStatus` (On hold / Dropped, or null to follow progress), `metadataEditedAt`, `shelfEditedAt`, `seriesEdited`

`author` and `series` are plain text, with no tables of their own. The series is read from the EPUB at import (`data/reader/OpfSeries`); books imported before schema 21 had theirs read once from their stored files (`SeriesFill`). One set or cleared by hand (`seriesEdited`) is never read over, and only those sync.

`Book.shelfStatus` (`core/model`) is the only place that decides whether a book is To read, Reading, Finished, On hold or Dropped.

### Contents and chapters

- `book_toc`: one row per book. `json` is the flattened contents, `resourceWeightsJson` the size of each chapter file. Page counts and time-left estimates come from those sizes. An empty list means the book has no contents; a missing row means they haven't been read yet.
- `chapter_reads` (`bookId`, `chapterId`): a row means the chapter is read.
- `chapter_progress` (`bookId`, `chapterId`): the furthest point reached, `updatedAt`, and `manuallyRead`.

### Annotations

- `highlights`: `locatorJson`, `text`, `colorArgb`, `note`, `style` (`highlight`, `underline`, `squiggly`, `strikethrough`; unknown styles are kept as they are), `createdAt`, `modifiedAt`.
- `bookmarks`: `locatorJson`, `href`, `chapterTitle`, `progression` (whole book, for ordering), `createdAt`.

Both use UUIDs, which sync relies on.

### Collections

- `collections`: `id`, `name`, `position`, `createdAt`.
- `book_collections` (`bookId`, `collectionId`): a book can be in many. There is no foreign key, because a synced membership can arrive before its collection.

### Reading time

- `reading_sessions`: `bookId`, `startedAt`, `seconds`, `uuid`, `bookSha256`, `pages`. `pages` is null for sessions from before version 20, and those are left out of every pace. At most 10,000 sessions are kept.
- `reading_days`: seconds per local calendar day.
- `reading_totals`: lifetime seconds, session count and longest session per book. These survive deleting the book.
- `reading_write_receipts`: ids of writes already applied, so a retry can't count twice.

### Settings and sync

- `reader_settings`: a book's own `ReaderSettings` as JSON.
- `sync_records`: the ledger, one row per synced record as last agreed with the server.
- `sync_metadata`: cursor, clock, device id, and pending "continue from" offers.

See [Sync](sync.md).

## Migrations

Every migration is additive; library data is never destroyed.

| To | Adds |
|---|---|
| 2 | `chapter_reads` |
| 3 | `reader_settings` |
| 4 | `book_toc` |
| 5, 6 | `reading_days`, `reading_sessions` |
| 7 | `highlights` |
| 8 | Started / finished times on books |
| 9 | `bookmarks` |
| 10, 11 | `chapter_progress`, then its manual mark |
| 12 | Chapter file sizes in `book_toc` |
| 13, 14 | Reserved, then early sync tables adopted |
| 15, 16 | `reading_totals`, `reading_write_receipts` |
| 17 | Sync turned on: portable locators, session UUIDs and hashes |
| 18 | `collections`, `book_collections`, manual status |
| 19 | Highlight notes, styles and edit times |
| 20 | Pages read in a session |

### Room Migration Rules

- Raise `YomuDatabase.VERSION`, write an explicit migration, and commit the exported schema.
- Cover it in `DatabaseMigrationTest` (needs a device).
- Never use destructive migration.
- A new field that should sync also needs its `RecordKind` updated.

## Identity Types

`BookId` is a value class (`core/model/Book`). Other ids are strings.

## Reader settings

`ReaderSettings` is one serializable class. The reading defaults live in DataStore; a book's own copy lives in `reader_settings` and, when present, **replaces the defaults entirely**. There is no field-by-field merge.

Fields that no longer have a control (the footer switches, `immersiveChrome`, `showFooter`) stay only because older app versions sync them.

Every field must be declared synced or device-local in `ReaderSettingsSync`; a test fails otherwise.

## Library View Preferences

`core/model/LibraryPreferences`, in DataStore:

- `sortMode`: Recent, Title, Author, Series, Unread. `syncedSort` is the one other devices are told: Series stays on this device, because older versions would undo it.
- `viewMode`: Comfortable, Compact, Covers, List
- `portraitGridColumns`, `landscapeGridColumns`: 0 = automatic, or 2 to 7
- `coverCrop`
- `lastTab`, `tabOrder`, `hiddenTabs`: this device only

## App settings

Also in DataStore: theme mode, pure black and the title font. `AccentSelection` and `ColorStyle` are still stored but nothing uses them. Installed fonts, saved reading themes and recent searches are kept in preferences too.

## Search

Library search filters the loaded books in memory. In-book search reads the chapter files each time. Neither has an index.

## Deletion Rules

Removing a book renames its files aside, deletes its row, contents, chapter state, settings, bookmarks, highlights and collection memberships in one transaction, then deletes the files. If the app dies midway, the next start finishes or undoes it.

Reading time is kept, so statistics don't shrink. Synced data is kept too: removing a book from one device doesn't remove it from the others.
