# Play Store Release Checklist

Use this checklist before each signed Google Play upload.

## Build and signing

- [ ] Confirm `versionCode` is higher than every previously uploaded artifact.
- [ ] Confirm `versionName` matches the public release version.
- [ ] Build a **signed release App Bundle** in Android Studio (`.aab` preferred for Play), not only an APK.
- [ ] Confirm the release variant uses minification and resource shrinking.
- [ ] Save the generated mapping file for each release if you need crash de-obfuscation.
- [ ] Install the signed release artifact on at least one phone and one tablet before uploading.

## Local validation commands

Run these from the repository root:

```bash
./gradlew clean
./gradlew lint
./gradlew test
./gradlew :app:assembleRelease
./gradlew :app:bundleRelease
```

Expected result: every command ends with `BUILD SUCCESSFUL`.

## Release smoke test

- [ ] Fresh install opens to the library without crashes.
- [ ] Import one valid EPUB through the in-app picker.
- [ ] Open an EPUB from Android Files / share sheet / email attachment if available.
- [ ] Duplicate import is detected or handled cleanly.
- [ ] Reader opens, closes, and restores progress after app restart.
- [ ] Reader settings persist: theme, font, brightness, layout.
- [ ] Search, sort, collections, book details, bookmarks and highlights work.
- [ ] Light, Dark and Pure black, and all six reading themes, are legible.
- [ ] Two devices sync against the production server: join by words and by QR code, and "Continue from" works both ways.
- [ ] Rotate the device and test tablet/wide layouts.
- [ ] Kill the app from recents, relaunch, and verify no data loss.
- [ ] Disable network and confirm dictionary/online features fail gracefully, and that a downloaded dictionary still answers.

## Play Console content

- [ ] App name, short description, and full description are final.
- [ ] App icon and feature graphic are uploaded.
- [ ] Phone screenshots are uploaded.
- [ ] Tablet screenshots are uploaded if advertising tablet support.
- [ ] Content rating questionnaire is complete.
- [ ] Target audience is selected correctly.
- [ ] Ads declaration is complete.
- [ ] App category is selected.
- [ ] Contact email is valid.

## Privacy and policy

- [ ] Publish `PRIVACY.md` at an active, public, non-geofenced HTML URL (not a PDF), enter that URL in Play Console, and confirm it matches the in-app policy.
- [ ] Data Safety form covers every network use: dictionary look-ups (word and language) and dictionary downloads (language, from GitHub), Wikipedia (word or phrase), Google Fonts (font names, including previews in the font library), the natural voices' download (Hugging Face), optional sync (encrypted reading data on Convex), web search and Wikipedia pages handed to the browser, and the device's text-to-speech provider.
- [ ] EPUB files and covers never leave the device. Everything else leaves only through sync, sharing or export.
- [ ] Explain each permission: `INTERNET` and `ACCESS_NETWORK_STATE` (the features above), `CAMERA` (scanning a sync code), and foreground media playback (reading a book aloud with the screen off).
- [ ] Confirm no test analytics, debug endpoints (release builds must use the production Convex URL), or sample credentials are shipped.
- [ ] Confirm backup/data extraction rules are intentional for user library data.
- [ ] Use the Open Reader name and final supplied logo consistently across the app, icon, screenshots, and descriptions; retain evidence of rights to every store-listing image and book cover.
- [ ] Select an accurate target audience. Open Reader is not specifically directed to children; do not opt into Families unless the app and listing are intentionally made compliant for children.

## Manifest and release behavior

- [ ] Verify every exported activity/receiver is intentional.
- [ ] Verify EPUB file-open and share intents work on release builds.
- [ ] Confirm no developer-only screen is reachable from launcher or normal navigation.

## After upload

- [ ] Upload to internal testing first.
- [ ] Add release notes.
- [ ] Test install from Play internal testing, not just local sideload.
- [ ] Watch Android vitals, pre-launch report, crashes, and ANRs.
- [ ] Promote gradually after internal testing passes.
