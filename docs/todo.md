# To do

What to do next, in order. Written on 28 December 2026 from the code and docs; nothing was built or run for it. Tick items off as they land, and delete them once the [Roadmap](roadmap.md) says so. What has been built, phase by phase, is in the roadmap.

## 1. Finish what's open

- [ ] Check the new navigation on a real phone and tablet: floating tabs, floating sheets, the back gesture, shrinking titles (looked at on an emulator at both sizes so far). Then update phase 14 in the roadmap.
- [ ] Check the Display sheet opening into Customise again once the new pages are in, then close [#20](https://github.com/itexpert120/yomu/issues/20).

## 2. Before release

- [ ] Regenerate the Baseline Profile. It dates from 20 November, before the redesign and before Readium's reader was removed. This wipes the library on the device used, so use an emulator.
- [ ] Test the signed release build: import, reading, sync between two devices, and an upgrade from an older version with real data.
- [ ] Go through the [Play Store release checklist](play-store-release-checklist.md).

## 3. Features after that

1. [ ] Natural voices for read aloud, each one another `SpeechEngine` behind `ReadAloudPlayer`. The device's own voice stays the default.
   - [ ] A downloaded model: Phonon 31M (Apache 2.0, English, 64.5 MB). Its ready-made voices only (no cloning or adding files), each with a sample to play. Speed, pace and temperature can be changed while it reads. Downloaded once from Hugging Face when chosen (pinned version, checked), never shipped in the app. On the processor first; try Vulkan and the NPU only if a Galaxy S24 needs it.
   - [ ] An online service with the reader's own key.
   - [ ] Later: a second voice for dialogue, then a voice per character.
2. [ ] Fonts from the reader's own files, and importing a folder.
3. [ ] An offline dictionary. Look-ups need a connection today.
4. [ ] Online book catalogues (OPDS). The biggest of the four.

## 4. Later

- [ ] Move user-facing text into string resources so the app can be translated: [#21](https://github.com/itexpert120/yomu/issues/21). It gets harder with every new screen.
- [ ] Split `ReadingExperience.kt` (1,415 lines) and `FoliateReaderEngine.kt` (1,065) when next working in them.
