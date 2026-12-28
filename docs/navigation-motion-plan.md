# Navigation And Motion

How screens open, close and go back. The code is in `app/navigation`; the general motion rules are in the [Design language](design-language.md).

## Screens

- **Home, Library and Statistics** are the tabs. They live in one host (`TopLevelTabs`) and stay composed, so switching never rebuilds a page.
- **The library is never torn down.** It is composed once under the navigation host and shows through while Home is on top.
- **Everything else** (Settings, Book details, edit book, reading defaults, fonts, sync, about, the reader) opens over the tabs.

## Back

Back closes the innermost thing first:

1. Keyboard, sheet or dialog
2. A selection
3. Search
4. The current page
5. A tab other than Home
6. The app, with Android's own animation

`MainActivity` never handles back itself.

**Every back looks the same**, whether from a gesture, the key or a button: the page slides off the end edge, and the page underneath holds still. During a gesture it follows the finger, then continues at the finger's speed. Letting go early puts it back.

| Going back from | What moves |
|---|---|
| A page, or the reader | The page slides away |
| A tab | The tab slides away |
| A book pane | The pane slides out and the library widens with it |
| A sheet | It follows the finger toward its own edge |
| A dialog | It slides down |
| Selection or search | Nothing until the gesture finishes |

While the reader hides the system bars, Android's first edge swipe only reveals them. Tap the page first, then swipe.

## Opening

| | |
|---|---|
| A page | Fades in over the old one within 150 ms, so there is never an empty frame |
| A book | Its cover moves to the middle of the page's colour, waits for the first page, then fades |
| A tab | The content slides 24dp and fades through |
| A sheet | Rises from its edge |
| The app | The splash holds until the library is ready, at most 900 ms |

With system animations off, these are cuts or a short crossfade.

## Traps

- A back gesture that starts while a page is still opening can't be previewed. `BackPreviewFrame` takes it and goes back once the page settles.
- `NavHost` runs the pop transition again on release, so a finished gesture must not be mistaken for a tap.
- Use `popWhenSettled` for back buttons. A plain pop during an opening transition can be dropped.
- Screens lay out against the bars' stable insets, so the reader hiding the bars doesn't move the page underneath.

## Check after a change

- A cancelled back swipe leaves everything as it was.
- Back never skips a page or shows an empty frame.
- Closing a book returns to the library at the same scroll position.
- Test on a phone, a landscape tablet, right to left, and with animations off.
