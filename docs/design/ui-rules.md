# Open Reader UI rules

27 December 2026. The rules every screen of the app is designed against. The approved drawings are `app-mockup.src.html` and `reader-mockup.src.html`, next to this file (sources: their covers, icons and fonts are filled in by a build script kept out of the repo).

The idea behind all of them: **the book is the interface. Everything else waits until it is asked for.**

## 1. What earns a place

1. **One main thing per screen.** The page, the book you are in, the time you read. It is the largest thing there.
2. **Place a control by how often it is used.**

   | Used | Where it goes |
   |---|---|
   | Every session | On the screen |
   | Now and then | One tap away, in the menu or Display |
   | Once | Customise or Settings |
   | Never by choice | Automatic, no setting |

3. **A setting never appears twice** on the way to the same thing. Reading defaults and Display are the same sheet.
4. **Adding something means asking what it replaces.** If nothing, it goes one level down.

## 2. Limits

- At rest, the reader shows two dimmed lines of small text in the margins and nothing else.
- Two floating buttons at most.
- A menu has five rows at most.
- A half sheet shows six kinds of control at most.
- One filled button per screen.
- Two levels deep at most: a sheet and one page inside it.

## 3. Surfaces

Four, and only one open at a time. A choice card over its own sheet is the one exception.

| Surface | For | Behind it |
|---|---|---|
| **Page** | The book, the library, the numbers | |
| **Card** | A quick choice, beside what was tapped | Not dimmed |
| **Half sheet** | Changing what you can still see | Not dimmed |
| **Tall sheet** | Lists, search, set-once options | Dimmed lightly |

- Close is always top right. The menu is always bottom right in the reader, top right elsewhere.
- Nothing covers text unless the reader asked for it. Messages use the bottom margin.
- Tablet: laid out like Apple Books on iPad. Places in the middle of the top, the large title under them, the gear at the end; no sidebar. Sheets become a panel 392 wide at the end edge; what changes the reading page is a card 600 wide floating at the bottom. The page is never covered edge to edge.

## 4. Look

- **Colour comes from covers and reading themes.** The app itself is neutral grey, white and ink, with no accent colour: progress and what is chosen are ink. Red is only for deleting and failing.
- **Chosen = ink ring or fill**, always with a check, bold text or a filled shape too. Never colour alone.
- **Space separates, not lines.** One hairline is allowed: where content scrolls under something fixed.
- **No icons beside labels** in settings lists. An icon replaces a word or it is not there.
- **Titles** are serif, in the title font chosen in Settings.
- **Other type** is Instrument Sans in six sizes: 32 title, 44 figure, 20 sheet title, 17 lead, 15 text, 13 quiet. Words from a book use the reading font.
- **Spacing** steps: 4, 8, 12, 16, 24, 32. Side margin 24.
- **Corners**: cover 4, field 16, card 26, sheet 36, button fully round.
- **Shadow** only on things that float.

## 5. Touch and motion

- Every target is at least 48 by 48, even when it looks smaller.
- Back shrinks the page in place under the finger, while the one before comes forward behind it; let go, and the two swap in a soft crossfade. The same everywhere.
- On a phone the tabs float in a capsule with search beside it. Pages slide side by side with the pill; nothing is resized around it.
- A page's title is one title: it shrinks as the page scrolls, and is never swapped for another.
- A sheet floats, with a handle, at one of two heights. What scrolls under its title dissolves; no lines.
- Things grow from where they were tapped: cards from the button, sheets from the bottom edge.
- Sheets follow the finger and settle on a spring. Cards take about 0.2 s, sheets about 0.35 s.
- No bounce, blur, zoom or 3D, except the page curl. Springs settle without passing their end.
- Nothing cuts: a changed value, period or theme crossfades in place, and nothing else moves for it.
- With system animations off, everything changes at once.

## 6. Messages

- One small capsule at the bottom. Never a bar, never two at once.
- Five words or fewer, then one action at most.
- It leaves after 4 seconds. Failures and offers stay until answered.
- An icon only when something failed.
- No message for what can already be seen: a bookmark that appears needs no "Bookmark added".
- **After a jump:** where to go back to, nothing about having jumped.
- **From another device:** where that device is, and "Go there". Never move the page unasked.

## 7. Words

- Say what it is: Display, Contents, Undo. No slogans, no exclamation marks.
- Buttons are verbs. Titles are nouns. Sentence case.
- Quiet text is for facts (6 min left, page 27), not for explaining a control. If a control needs explaining, rename it.
- Empty: what is missing, then how to start. Failed: what happened, what is safe, one way on.
- The app is "Open Reader" everywhere.

## 8. Reading themes

- Six built in, each for a kind of light: **White** (daylight), **Paper** (long reading), **Sepia** (lamplight), **Grey** (evening), **Night** (before sleep, little blue), **Black** (OLED, lights off).
- Page text is at least 7:1 on its page. Quiet text is at least 4.5:1 on the page and on sheets.
- Sheets, cards and messages take the theme of the page.

## 9. Reading fonts

- Five built in. Each has a job no other one does: **Lora** (everyday serif, the default), **Merriweather** (strong and wide), **Garamond** (like a printed book), **Open Sans** (plain sans), **Atkinson** (clearest letters).
- The same text size looks the same size, and as heavy, in every font and on every page colour.
- A font someone already uses is never taken away.

## 10. Before a screen ships

- [ ] What is the one thing here? Is it the largest?
- [ ] Can anything be removed, merged or made automatic?
- [ ] Within the limits in section 2?
- [ ] Targets 48, text 4.5:1, chosen state clear without colour?
- [ ] Works at 200% system text, with TalkBack, and with animations off?
- [ ] Checked in light, dark, black, on a phone and a tablet?
- [ ] Empty, loading, failed and offline drawn?

## 11. When to break a rule

A rule may be broken only for one of these reasons:

1. **The book needs it.** For example, a picture opens on black whatever the theme.
2. **Someone could not use it otherwise.** Large text, TalkBack, one hand, low sight.
3. **Android requires it.** Permission dialogs, system pickers, the keyboard.
4. **It was tried and lost.** The version that follows the rule was built, compared, and is worse. Looking better in a drawing is not enough.

**How:** break one rule, in one place. Write it in the list below with the reason and what was tried. In a mockup, mark the element `data-break="rule: reason"`; an unmarked break fails the check.

**Never broken, for any reason:**

- Targets of 48, and text contrast.
- Nothing covers the text unasked, and the page never moves unasked.
- Deleting can be undone, or is confirmed first.
- What a reader has already set up stays as they set it.

**Three breaks of the same rule mean the rule is wrong.** Change the rule instead of adding a fourth.

### Breaks in use

- `contrast`: the chapter's name and the page number are dimmed to 3:1 while reading (asked for by the user on 28 December 2026, so the margins don't draw the eye). A tap brings them back above 4.5:1. `ReaderPageTest` holds every theme to the same 3:1.

## 12. How they are enforced

| Checked by a script on every state of the drawings, in every theme | Checked by eye, with section 10 |
|---|---|
| `target` 48 by 48, by real hit testing | One main thing |
| `contrast` 4.5:1 for all text, 7:1 for the page | Whether a control earns its place |
| `type` only the six sizes | Wording |
| `ink` one filled button | Motion |
| `floating` two floating buttons | |
| `menu` five rows | |
| `message` one at a time, five words, one action | |
| `cover` no message over page text | |
| `break` a reason for every break, three at most per rule | |

A failing check means the screen is not finished. When the design is built, the same limits become tests in the app, next to the contrast test that is already there (`YomuThemeTest`).
