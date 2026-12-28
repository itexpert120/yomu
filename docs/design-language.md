# Design Language

Open Reader's look is **Stack**, its own design system in `core/designsystem`: a grey desk, white sheets that slide up, ink text, and real covers. Material 3 sits underneath for behaviour only: touch targets, focus, semantics and springs.

[UI rules](design/ui-rules.md) says what a screen may contain. This page says what to build it from. If the two disagree, the UI rules win.

## Principles

1. The book is the interface. Everything else waits until it is asked for.
2. Colour comes from covers and reading themes. The app is neutral, with **no accent colour**: progress and what is chosen are ink.
3. Tablets get their own layout, not a stretched phone.
4. Motion explains where something came from, then stops.
5. Prefer doing it automatically to adding a setting.

## Colour

Tokens are in `StackTokens.kt`, read through `YomuTheme.stack`, with Light, Dark and Black versions.

| Token | For |
|---|---|
| `desk` | Behind everything |
| `sheet` | Pages, cards, lists |
| `elevated` | Floating sheets and dialogs, one step lighter in the dark |
| `raised` | Fields, chips, tracks |
| `lifted` | A chosen chip on a raised track |
| `ink`, `onInk` | Text, progress, filled buttons |
| `body`, `muted`, `faint` | Quieter text |
| `rule`, `track` | Hairlines, slider tracks |
| `danger` | Deleting and failing only |

In the dark, height is lightness: desk, sheet, elevated, raised, lifted. `YomuThemeTest` checks that order and the contrast of text.

Highlight colours are in `YomuTheme.reading`. Reading themes are in `ReaderSettings`; the reader's own surfaces use the page's colours.

## Type

- **Titles** are serif, in the title font chosen in Settings: Literata (default), Lora, Garamond, Bitter or Cardo.
- **Everything else** is Instrument Sans.
- Use `StackType` styles, never a literal size.

## Space and shape

- Gaps come from `YomuTheme.space`; the side margin is 24dp.
- Shapes come from `YomuShapeTokens`: cover 4, tile 16, hero 24, pill.
- A phone sheet's top corners follow the display's own (`yomuSheetCorner()`).
- Covers are always 2:3 and shown as they are, with one soft shadow.
- Only things that float have a shadow.
- Where content scrolls under something fixed, one hairline fades in (`YomuScrollEdge.kt`).

## Which primitive

| Need | Use |
|---|---|
| Button | `YomuButton` (one Primary per screen), `YomuIconButton` |
| Pick one of a few | `YomuConnectedChoiceGroup` |
| On or off | `YomuTogglePill` |
| Settings row or group | `YomuSettingRow`, `YomuSettingGroup` |
| Sheet | `YomuBottomSheet` with `YomuSheetHeader` or `YomuSheetTabsHeader` |
| Confirm something | `YomuDialog` |
| Message | `YomuNotice` |
| Nothing to show | `YomuEmptyState` |
| Loading | `YomuSkeleton` where the layout is known, otherwise `YomuLoadingState` |
| Two columns | `YomuTwoPane` |

`YomuBottomSheet` picks its own form: a bottom sheet on phones; from 600dp, a panel at the end edge; and with `dim = false`, a card floating over the page.

Icons are `StackIcons` (Material Symbols, weight 300). Add one through `tools/stack-icons/generate_stack_icons.py`.

## Layout

| Width | |
|---|---|
| Under 600dp | Tabs along the bottom, one column |
| 600dp and up | Tabs along the top, sheets at the side |
| 840dp and up | Settings and Statistics split in two |
| Wide landscape | A book opens beside the library |

There is no sidebar or rail.

## Motion

- Geometry uses the theme's spatial springs, opacity the effects springs. No raw `tween` or `spring` in feature code.
- Nothing overshoots, bounces, zooms or blurs. The page curl is the one exception to staying flat.
- Read animated values while drawing or laying out, not while composing.
- A changed value or theme crossfades in place.
- With system animations off, changes happen at once.

See [Navigation and motion](navigation-motion-plan.md).

## Accessibility

- Touch targets are at least 48dp.
- What is chosen is never shown by colour alone.
- Page text is at least 7:1 on its page, quiet text at least 4.5:1.
- Screens must work at 200% text size, right to left, and with TalkBack.

## Boundaries

- `core/designsystem` must not depend on `feature/*`.
- Check primitives alone in the DevGallery (`app/devgallery`).
