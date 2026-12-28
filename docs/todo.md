# To do

What to do next, in order. Written on 28 December 2026 from the code and docs; nothing was built or run for it. Tick items off as they land, and delete them once the [Roadmap](roadmap.md) says so. What has been built, phase by phase, is in the roadmap.

## 1. Finish what's open

- [ ] Check the new navigation on a real phone and tablet: floating tabs, floating sheets, the back gesture, shrinking titles (looked at on an emulator at both sizes so far). Then update phase 14 in the roadmap.
- [ ] Check the Display sheet opening into Customise again once the new pages are in, then close [#20](https://github.com/itexpert120/yomu/issues/20).

## 2. Before release

- [ ] **Decide:** is whole-book read-aloud in 1.0? Its player and service exist, but nobody can start it. Suggested: leave it out, and make it the first update.
  - If out: remove `ReadAloudService` and the two foreground-service permissions from the manifest until it returns.
  - If in: build the controls first (see 3).
- [ ] Regenerate the Baseline Profile. It dates from 20 November, before the redesign and before Readium's reader was removed. This wipes the library on the device used, so use an emulator.
- [ ] Test the signed release build: import, reading, sync between two devices, and an upgrade from an older version with real data.
- [ ] See the first run of the GitHub check (`.github/workflows/check.yml`: tests, lint and `spotlessCheck` on every push) pass.
- [ ] Go through the [Play Store release checklist](play-store-release-checklist.md).

## 3. Features after that

1. [ ] Controls for whole-book read-aloud.
2. [ ] Fonts from the reader's own files, and importing a folder.
3. [ ] An offline dictionary. Look-ups need a connection today.
4. [ ] Online book catalogues (OPDS). The biggest of the four.

## 4. Later

- [ ] Move user-facing text into string resources so the app can be translated: [#21](https://github.com/itexpert120/yomu/issues/21). It gets harder with every new screen.
- [ ] Split `ReadingExperience.kt` (1,415 lines) and `FoliateReaderEngine.kt` (1,065) when next working in them, such as for read-aloud.
