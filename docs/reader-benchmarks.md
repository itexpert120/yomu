# Reader launch benchmarks

`ReaderLaunchBenchmark` imports deterministic 24-chapter and 1,500-chapter EPUBs through
the app's external-open workflow. The benchmark APK shares only its generated fixture
directory through a non-exported, grant-based FileProvider. No production seeding endpoint
or user library reset is required.

Each iteration opens Chapter 1 before preparing one distinct entry point:

- Library: return to the library and use the fixture's Resume action.
- Book Details: remain on details and use its Read/Resume action.
- Non-current chapter: remain on details and open Chapter 2.

Measurement includes frame timing and the `reader.open` trace. Readiness selectors come
from `ReaderRenderState.Ready` after the common styling/content/pre-draw gate, and require
the expected chapter resource. Missing controls, failed imports, and readiness timeouts
fail the run. A negative-control test requires an intentionally missing entry to fail.

Run on an isolated device or emulator with the Gradle wrapper:

```powershell
.\gradlew.bat :benchmark:connectedBenchmarkAndroidTest
```

The benchmark build is release-like, minified, profileable, and signed with the local debug
key solely for installation. Production release signing is unchanged. AndroidX rejects
emulators for trustworthy performance numbers; to verify harness correctness on an emulator:

```powershell
.\gradlew.bat :benchmark:connectedBenchmarkAndroidTest "-Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR"
```

Emulator results show that the harness works, not how fast the app is. The roadmap's 30%/20% improvement targets
haven't been measured on real devices.

## Library and Baseline Profile

`LibraryBenchmark` covers the library. `BaselineProfileGenerator` writes the profile checked in under
`app/src/release/generated/baselineProfiles`:

```powershell
.\gradlew.bat :app:generateBaselineProfile "-Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR"
```

**These builds use the app's own id, so running them wipes the library on that device.** Generate the profile again
after large changes to start-up, the library or opening a book.
