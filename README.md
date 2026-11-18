# ShareSafe: an on-device screenshot redactor for Android

Before you send a screenshot, share it to ShareSafe first. On the phone, with nothing uploaded, it finds
card numbers, bank accounts, IDs, OTPs, phone numbers, emails, addresses, faces and payment QR codes,
covers them with **solid** masks, strips hidden photo data, and passes the clean image on to WhatsApp
(or wherever you were sending it).

`Screenshot → Share → "Redact with ShareSafe" → check the boxes → Share safely`

## Why it's different
- **Lives in the share menu.** No new habit, no importing images into another app.
- **Checksums, not guesses.** A 16-digit number is a card only if it passes **Luhn**; IBANs must pass
  **mod-97**, US routing numbers the **ABA** checksum, Aadhaar the **Verhoeff** check. Account numbers
  and OTPs need a nearby label ("A/c", "OTP", "verification code"), checked geometrically (same row or the line above).
- **Solid masks, never blur.** Blurred text can sometimes be recovered. Masks are solid fills on a
  re-encoded PNG, so the original pixels are gone.
- **Hidden data removed.** Every output is re-encoded, then checked chunk-by-chunk for EXIF/text/time
  metadata; if any is found the image is not shared (fail closed).
- **Fully on-device.** ML Kit text recognition, entity extraction, face detection and barcode scanning.
  No accounts, no analytics, no crash reporters. Originals are deleted as soon as you've shared.
- **Light.** Built to run smoothly on 4 GB and 6 GB RAM phones (see below).

## How detection works
```
decode (memory-capped) → OCR (ML Kit, bundled) → TextIndex (text ↔ pixel boxes)
   → [ML Kit entities + checksum/keyword detectors]  ∥  [faces + QR/barcodes]
   → merge (one box, strongest label) → policy (your settings) → review → solid masks → PNG → share
```
| Detector | Rule |
|---|---|
| Card | 13–19 digits, **Luhn**, already-masked `•••• 1234` ignored |
| IBAN (EU) | country length + **mod-97 = 1** |
| Routing (US) | 9 digits near "routing/ABA/RTN" + **ABA checksum** |
| SSN (US) | `AAA-GG-SSSS`, invalid areas/groups/serials rejected |
| Aadhaar (IN) | 12 digits, **Verhoeff**, first digit 2–9 |
| PAN / IFSC / UPI (IN) | format rules; UPI handles from a known list |
| Account number | 9–18 digits **only near** "A/c", "Account", "Konto", "Conto"… |
| OTP | 4–8 digits **only near** "OTP", "code", "verification", "do not share"… (not "PIN code") |
| Passport / ID | near "Passport", "ID No", "Document No"… |
| Email / phone | regex fallbacks (so the airgapped build still finds them) |
| Address | house number + street word ("97 Hauptstrasse", "12, MG Road", "Flat 302"), postcodes ("IL 62704", "NW1 6XE"), or any address-shaped line under "Address", "Deliver to", "Ship to"… (a city + number alone never counts) |

All detection rules live in the `:core:domain` module: plain Kotlin with no Android dependency and
205 unit tests (`./gradlew :core:domain:test`, a few seconds on the JVM).

## Project structure
```
core/domain/            pure Kotlin module (the compiler forbids android.* here)
  detectors/            one class per rule (Luhn, IBAN, Aadhaar, OTP, …) + DetectorRegistry
  text/                 TextIndex (OCR lines → char offsets → word boxes), KeywordProximity
  model/ perf/ bench/   Detection types, PerformanceBudget (4/6/8 GB tiers), benchmark metrics
  DetectionMerger, Policy
app/
  data/                 Android side: ML Kit engines, image decode/mask/encode, Room history,
                        DataStore settings, sharing. Flavour-specific engines in src/standard, src/airgapped
  di/                   Hilt modules
  ui/navigation/        Screen (destinations), NavState (back stack), AppRoot (host)
  ui/<feature>/         home, review, history, settings, onboarding, benchmark: screen + ViewModel
  ui/components/        shared building blocks, icons, adaptive layout, enum labels
  ui/theme/             colours, type scale, spacing
  res/values/strings.xml  every visible text (translatable)
```

### The address model: nothing to set up
The standard build uses Google's free on-device ML Kit entity model for street addresses. The app
downloads it by itself on first launch (a few MB, once); you never pick or add a model. It is a
second opinion: the app's own `AddressDetector` finds addresses without it, so without internet (or
in the airgapped build, which has no internet permission) addresses are still found.

## Results (fill in with real runs)
Generate the fake test set, push it to the phone, then Settings → Benchmark → Run → Export CSV.

| Device (year, RAM) | Flavour | Set | Time / image | Recall | Recall without addresses | Precision | Leak rate | False masks / image |
|---|---|---|---|---|---|---|---|---|
| Android emulator, API 36, 4 GB (LOW tier)* | standard, address model not downloaded | tuning (84) | 0.75–2.6 s | 81.4% | 98.8% (166/168) | 100% | 18.6% | 0.00 |
| Android emulator, API 36, 4 GB (LOW tier)* | standard, address model not downloaded | held-out (21) | 0.79–2.7 s | 82.4% | 100% (42/42) | 100% | 17.6% | 0.00 |
| **Realme 12x (RMX3998), 2024, 6 GB, Android 16 (MID tier), release build** | standard, address model ready | tuning (84) | 0.60 s | 97.5% | 98.2% (165/168) | 98.2% | 2.5% | 0.05 |
| **Realme 12x (RMX3998), 2024, 6 GB, Android 16 (MID tier), release build** | standard, address model ready | held-out (21) | 0.59 s | 100% | 100% (42/42) | 98.1% | 0.0% | 0.05 |
| **Realme 12x (RMX3998), 2024, 6 GB, Android 16 (MID tier), release build** | airgapped (no model, no internet permission) | tuning (84) | 0.58 s | 97.1% | 97.6% (164/168) | 100% | 2.9% | 0.00 |
| **Realme 12x (RMX3998), 2024, 6 GB, Android 16 (MID tier), release build** | airgapped (no model, no internet permission) | held-out (21) | 0.58 s | 100% | 100% (42/42) | 100% | 0.0% | 0.00 |
| real phone, 4 GB | standard | … | … | … | … | … | … | … |

\* Emulator timings swing with host load and Windows background throttling; only real phones count for speed.
Every leak in these runs is an address (needs the one-time entity model) except two emails OCR misread
(`tbecker@inbox.example` read with the `@` missing; one word box narrower than its text).
Raw CSV: `tools/testset/results_emulator_4gb.csv`.
Realme 12x: per stage OCR ~0.15 s, address model ~0.02 s, rules ~2 ms, faces + QR ~0.52 s (they run in
parallel with the text steps). Addresses: 43/45 found in both builds. Remaining wrong boxes (standard
only, 5 in 105 images) come from the address model starting an address one word early, inside the
recipient's name. Raw CSVs: `tools/testset/results_realme12x_6gb.csv`, `…_airgapped.csv`.

Found only on the real phone, and fixed:
- R8 removed ML Kit's reflective constructors, so in release builds no ML Kit client could start
  (debug and unit tests were fine). Fixed with a keep rule plus a build check that fails the release
  build if it happens again.
- With the address model active, ML Kit called transaction references ("Ref 5756843843",
  "UPI/154809068112/…") phone numbers: contact precision 52.6% → 100% after requiring a phone label
  for model-only phone spans (`EntityGate`), with recall unchanged. Overall precision 74.6% → 98.1%.
- Addresses relied only on the model (so the airgapped build found none, and the model often kept only
  the city line of an address). `AddressDetector` (house number + street word, postcodes, address
  labels like "Deliver to") raised address recall 82.2% → 95.6% (held-out 77.8% → 100%), and the
  airgapped build from 0% → 95.6% with no wrong boxes.

Before → after tuning on the first run (PRD phase 7: "fix the worst detectors, report before and after"):
account recall 96.7% → 100%, contact recall 90.3% → 97.2%, precision 95.8% → 100%, false masks/image 0.08 → 0.00.
Fixes: OCR-noise-tolerant email, IFSC/IBAN with `o` read for `0`, reference numbers ("Ref", "UTR", "UPI/…/")
no longer flagged as phones or Aadhaar. Each case is a regression test in `OcrNoiseTest` / `BenchmarkFixesTest`.

Held-out images (every 5th, never looked at while tuning) are reported separately.

## Runs smoothly on 4 GB / 6 GB phones
One `PerformanceBudget` (picked from the phone's RAM) controls every memory-hungry step:
ML models run one at a time on 4 GB phones; detection images are capped; very tall scrolling screenshots
are scanned in strips; previews are GPU (hardware) bitmaps and only the visible page is in memory;
several images are processed one by one; ML models are released when the app goes to the background.
No `largeHeap`, no image or icon libraries, R8 + resource shrinking, per-ABI APKs. Details: `docs/PRD.md` §6.1.

## Privacy
- Everything runs on the phone. Images never leave it.
- **standard** flavour downloads one thing, once: ML Kit's English entity-extraction model (a few MB),
  used to find addresses. Nothing else uses the network.
- **airgapped** flavour has **no INTERNET permission** at all (the build fails if a library adds it back).
  It relies on OCR + the checksum/keyword detectors.
- History (optional, on by default) keeps only the masked copy and counts, never the original.

## Build & install
Requirements: JDK 17 (Android Studio's bundled JBR is fine), Android SDK 37. Open in a 2026 Android Studio
(AGP 9.5 needs it) or use the command line:
```
./gradlew installStandardDebug          # or installAirgappedDebug
./gradlew assembleStandardRelease       # per-ABI APKs in app/build/outputs/apk/standard/release
```
Test set: `tools/testset/generate.ps1` renders fake screens in headless Chrome and writes labels automatically.
```
powershell tools/testset/generate.ps1 -PerType 15
adb push tools/testset/out/. /data/local/tmp/bench/
adb shell "run-as com.sharesafe.app sh -c 'mkdir -p files/benchmark && cp /data/local/tmp/bench/* files/benchmark/'"
```

## Limits, stated honestly
- Handwriting and very small or stylised text may not be read by OCR. Use "Draw box" on the review screen.
- Names and dates of birth are not detected automatically yet (planned: on-device LLM, see `IDEAS.md`).
- Addresses need the entity model (standard flavour); the airgapped build can't find them on its own.
- Huge camera photos (> 16 MP on 4 GB phones) are reduced in size to fit in memory; you're told when it happens.

## Stack
Kotlin 2.4 · Jetpack Compose (Material 3) · Hilt · Room · DataStore · Coroutines · ML Kit · AGP 9.5 / Gradle 9.9
