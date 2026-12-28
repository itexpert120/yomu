# Reader Feature Spec

What the reader and the pages around it do today. For how it should look and behave, see the [UI rules](design/ui-rules.md); for ideas not built, the [Roadmap](roadmap.md).

## The page

The text owns the screen. Reading is always full screen, with the system bars hidden and the page running under the camera cutout.

- **At rest:** the chapter's name in the top margin and the page number in the bottom one, plus a small mark on a bookmarked page. All of it is dimmed.
- **After a tap in the middle:** the chapter's name comes to full strength, and two round buttons appear: close (top right) and menu (bottom right). A bare progress bar takes the page number's place; drag or tap it to move through the chapter, and the top line names the page under the finger. It all leaves by itself after five seconds, or with another tap (with TalkBack on, it stays).
- **Immersive pages** (off by default, pages only): nothing in the margins at rest, and the text takes their room. A tap brings the words and controls over the page, as in scroll mode.
- **Menu:** Contents, Search, Display, Bookmark. While it is open the top line shows the time left in the chapter.
- Everything takes the colours of the reading theme.
- **Messages** are one capsule in the bottom margin: going back after a jump, a failed save, a newer position from another device.
- On a half-folded device the page stays above the hinge and the menu below it.

## Engine

foliate-js shows every book. Readium only parses the files: metadata, covers, contents and chapter sizes. Positions, bookmarks and highlights made by earlier versions, which could read with Readium, still open in the right place.

## Turning pages

| | |
|---|---|
| Page turn | Curl (Android 13 and up, the default), Slide, No animation, or Scroll |
| Edge taps | The outer thirds turn the page, in the book's direction. Can be switched off. |
| Two pages | On a wide landscape screen. Can be switched off. |
| Scroll | One chapter at a time; pulling past the end carries on to the next |
| Keys | Page Down / Page Up and Space / Shift+Space go forward and back; the left and right arrows follow the book's direction. Page-turner remotes send some of these. |
| Volume keys | "Volume keys turn pages" (off by default, this device only): down goes forward, up back. While audio plays they change the volume. |

With system animations off, pages change at once.

A key turns the page the way a tap would. In Scroll it moves by just under a screen and carries on to the next chapter at the end. A held key turns one page. Keys are left alone while a sheet, the menu, a selection, a picture or a text field is open; with only the two round buttons and the bar showing, the first key puts those away.

## Finding a place

- **Contents, Bookmarks, Highlights** are one tall sheet with three tabs. Contents looks like a printed contents page: number, name, page, and a check once read. In a long book only the volume being read starts open. One field finds a chapter by name or a printed page by number. The line at the top says how long is left in the chapter and which page this is.
- **Search** covers the whole book, ignores case and accents, and remembers the last five searches on this device. It has no whole-word or range options.
- **Back to page 112** appears after any jump (contents, search, progress bar, link), once the controls have gone, and leaves after three page turns or eight seconds.
- **Footnotes** open in a card over the page.
- **Pictures** open full screen with zoom, Save and Share.

## Pages, progress and time

- A book's length is a page count: 250 words a page, worked out from the size of its chapter files. A book with printed page numbers shows those in the reader. A percentage shows only until the contents are indexed.
- Time left uses the reader's own speed in this book, or 250 words a minute until there is enough reading to go by.
- Reading time counts only while the reader is open and in front.
- **A book finishes at the end of its story.** Reading on past it into an afterword, acknowledgements, notes, an index, "about the author" or a preview of another book finishes the book; an epilogue is still story. The book says where that is: its own landmarks, guide and `epub:type` first, then well-known titles in the contents. When neither is clear, only the last page of the last file counts. Never a percentage.
- Jumping there (contents, search, a link, the progress bar) finishes nothing.
- The bottom capsule says "Book finished", with **Undo**. Undone, the book stays on Reading on this device until it is marked Finished by hand. A book On hold or Dropped keeps that status and shows no capsule.
- Page counts and time left still cover the whole book.

## Display

One menu, shared by the reader and Settings → Reading defaults. In the reader, changes apply to that book only.

**First level:** text size, page turn, brightness (with automatic), and the themes.

**Customise:**

- **Font:** a row each, in its own face with what it is good for: Lora (the default), Merriweather, Garamond, Open Sans, Atkinson. Then the installed Google Fonts, all of them, and "Get more fonts". Literata, Bitter, Figtree and older fonts stay for readers who use them. Each built-in font has its own size, line height, and weight on light and dark pages.
- **Text:** spacing (Tight, Normal, Open, or Custom with sliders for line spacing, margins and paragraph spacing), alignment (Auto, Left, Justify), new theme.
- **Pages and screen:** tap the edges to turn, volume keys turn pages, two pages in landscape, immersive pages, scrollbar (scroll only), adapt pictures to dark pages, keep the screen on, extra dim, and reset this book to the defaults.

**Themes:** White, Paper, Sepia, Grey, Night, Black, and any the reader saves.

**Done automatically, with no setting:** hyphenation (except when aligned left), at least two lines of a paragraph at the top or bottom of a page, and hanging punctuation.

## Selecting text

Copy, Highlight, Look up, Search in book, Search web, Read aloud, Read aloud from here, Share, Copy with citation, then actions from other apps on the device.

- **Look up** opens a card with a Dictionary tab (in the text's own language, or English when there is no entry), a Wikipedia tab, and Translate, which hands the text to the device's translation app. Short phrases open on Wikipedia. Words inside a definition can be looked up too. Eight languages can be downloaded (Settings → Dictionaries, the card's ⋯ menu, or a line under an online definition that × puts away for good) and are then looked up on the device first; anything else needs a connection.
- **Read aloud** speaks the selection. **Read aloud from here**, or Read aloud in the reader's menu, reads the book on from there, in the full-screen player. Its voice sheet has the speed, the expression, the device's voices and the **natural voices**: a 75 MB download, kept on the device, English only, offered where the processor can run them.
- Reading a book aloud marks the sentence and the word, and turns the page after them. A reader who turns away keeps their page until the voice is on it again. A capsule over the progress bar has the cover, a sentence back, play, a sentence on, and stop. The cover brings the player back.
- The player shows the cover or the chapter's text (tap a sentence to read on from it), a slider through the chapter, chapter and sentence skips, speed and voice, and a timer to stop after 15, 30 or 60 minutes or at the chapter's end.
- It goes on in the background, with controls in the notification and on the lock screen. Closing the book stops it.
- **Highlights** have a colour, a style (highlight, underline, squiggly, strikethrough) and a note. Deleting a highlight or bookmark can be undone.

## Export and import

A book's highlights, notes and bookmarks go out through the share sheet as Markdown, HTML or Open Reader JSON. JSON comes back in after a preview, without duplicates. Highlights Calibre saved inside an EPUB can be imported too.

## Library

- **Home:** books in progress, each on a card in its cover's colour, then what is next.
- **Library:** books in no collection first, then a row for each collection, then one for each series of two books or more. Holding a book selects it. Search covers every book. Sort by Recent, Title, Author, Series or Least read; Series goes by name, then number, with books in no series last.
- **Series:** the name and number come from the EPUB (EPUB 3 collections or Calibre) and show in Book details as "Harbour Tales, book 2". Both can be changed under Edit details. Two or more books of a series get a row of their own in the library, after the collections, in series order; it opens as a page. A single book of a series stays with the others.
- **Adding books:** choose files, or open or share an EPUB from another app. There is no folder import.
- **Status:** To read, Reading and Finished follow progress; On hold and Dropped are set by hand and always win.
- **Launcher shortcuts:** Search library, Import books, Statistics, and Continue with the current book.

## Book details

A page in the cover's colour; beside the library on a landscape tablet. It has the cover, page count and time left, the contents with read marks, and marking chapters as read (one, several, or everything up to here).

## Statistics

The year first: books finished, hours, and their covers. Then every day read, one day, week or month at a time with the books it went to, and reading habits: runs of days, usual hour, longest day, pages an hour. Last, time by book.

## Rules worth keeping

- Contents must stay a lazy list with **no item keys**. Books can have thousands of chapters, and the same link can appear twice.
- A setting that can't apply says what it needs ("Pages only", "Dark only") instead of disappearing.
- Another device's position is offered, never applied while this device has its own.
