# ShareSafe: rules for Claude
- Read docs/PRD.md before any work. Only do the phase I name.
- Kotlin + Jetpack Compose + Hilt + Room + ML Kit. Ask before adding any other big library.
- Everything in domain/ (module :core:domain) stays plain Kotlin (no android.* imports) and is unit-tested.
- Tests first for every detector and for TextIndex.
- Privacy rules: never upload images, never add analytics/crash SDKs, never keep the original image.
- Masks never contain any pixel from the hidden area: every style first covers it with a hard-edged
  fill; patterns only from a position seed (`MaskPatterns`). Never real blur or pixelation of content.
- After a change: ./gradlew :core:domain:test, then ./gradlew installStandardDebug, then check
  `adb logcat -d | grep -i -E "sharesafe|AndroidRuntime"` for crashes.
- Detection runs on Dispatchers.Default, never on the main thread.
- Never commit real personal data. Test images use fake data only.
- When a build fails, read the full Gradle error and fix the cause, don't guess.
- Commit at the end of each phase with a clear message.

## Must run smoothly on 4 GB and 6 GB RAM phones (PRD 6.1)
- All memory limits come from `domain/perf/PerformanceBudget` (tiers LOW / MID / HIGH by RAM). Never hard-code sizes.
- Never decode a full-size bitmap except the one output copy in `ImageStore.renderMasked`; recycle it after encoding.
- Analyse and render multiple images ONE at a time. Never hold more than `previewCacheSize` previews.
- ML Kit clients go through `LazyClient` so they can be released on `onTrimMemory`.
- No `android:largeHeap`. No new heavy libraries (no material-icons-extended, no Coil/Glide unless asked).
- Judge speed on a release build (`assembleStandardRelease`), not debug.

## Toolchain (one compatible set; upgrade together, never one piece alone)
- AGP 9.5.x has built-in Kotlin: do NOT apply `org.jetbrains.kotlin.android` or `kotlin-kapt`.
- Kotlin version = the KGP classpath entry in the root build.gradle.kts = the Compose compiler plugin version.
- KSP 2.3.x (>= 2.3.6 for AGP 9), Hilt >= 2.59.2, Gradle >= 9.6, JDK 17.
- On Windows: `$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"` before `gradlew.bat`.
