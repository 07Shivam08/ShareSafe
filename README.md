# ShareSafe

**Hide what matters before you share.** ShareSafe is an Android app that finds the private details
in a screenshot (card and account numbers, IDs, names, OTPs, phone numbers, emails, addresses,
faces, payment QR codes) and covers them with solid black boxes, **entirely on your phone**.
Nothing is uploaded and there are no accounts. You don't need to open the app first: share a
screenshot to it from any app.

`Screenshot → Share → "Redact with ShareSafe" → check the boxes → Share safely`

<p>
  <img src="docs/screenshots/home.png" width="19%" alt="Home screen" />
  <img src="docs/screenshots/scanning.png" width="19%" alt="A screenshot being scanned" />
  <img src="docs/screenshots/review.png" width="19%" alt="Private details covered" />
  <img src="docs/screenshots/home-dark.png" width="19%" alt="Home screen in dark mode" />
  <img src="docs/screenshots/onboarding.png" width="19%" alt="First-run screen" />
</p>

<sub>All screenshots use made-up data.</sub>

## Download

Get **`ShareSafe.apk`** from the [latest release](https://github.com/07Shivam08/ShareSafe/releases/latest).
It works on almost every phone from about 2017 on. For a very old phone, take
`ShareSafe-universal.apk` instead. Android 8.0 or newer is required.

**Installing** (the app is not on the Play Store, so Android asks a few questions):
1. Open the downloaded file. If asked, allow installing apps from that source (your browser,
   WhatsApp or Files), then go back.
2. If Play Protect says the app is unknown, tap **More details → Install anyway**. It says this
   for every app that doesn't come from the Play Store.
3. Open ShareSafe once while online: it downloads a small address-reading model (a few MB, once).
   After that everything works offline.

There is also **`ShareSafe-airgapped.apk`**: the same app with **no internet permission at all**.
It finds addresses with its own rules instead of the downloaded model.

## How to use it

1. **Share a screenshot to ShareSafe.** In any app, tap Share and pick *Redact with ShareSafe*.
   Or open ShareSafe and tap *Choose screenshots* (up to 10 at once).
2. **Watch it scan.** A line sweeps over the image while it is read on your phone. Then the black
   boxes land on every private detail it found.
3. **Check the boxes.** Tap the palette button to pick how they look: solid black, labelled,
   safe mosaic, frosted, marker or erase (your default is in Settings).
   - Tap a box to hide or show it.
   - Use the chips at the top (*ID · 4*, *Name · 3*) to hide or show a whole kind at once.
   - Missed something? Switch to **Draw box** and drag over it. The box snaps to whole words.
     Pinch or double-tap to zoom; tap a box you drew to remove it; *Undo* brings it back.
   - Long-press a box to see why it was found.
4. **Share safely** sends the covered copy straight on to WhatsApp (or wherever you were going),
   or save it to your gallery. The original is deleted from the app right away.

### What gets hidden

| Kind | Examples | How it is found |
|---|---|---|
| Card | 16-digit card numbers | must pass the **Luhn** checksum; `•••• 1234` is left alone |
| Account | bank account, IBAN, US routing, IFSC, UPI ID | **mod-97** (IBAN), **ABA** checksum (routing), format rules, or a nearby "A/c" / "Account" label |
| ID | Aadhaar, PAN, SSN, passport, and numbers labelled *Roll No*, *Enrollment No*, *Login ID*, *Customer ID*, *Policy No*… | **Verhoeff** (Aadhaar), format rules, or the label next to it |
| Name | after *Name*, *Student Name*, *Father Name*, *Account holder*, *Deliver to*… | the label, never a guess (*Bank Name: HDFC* is not a person) |
| OTP | 4–8 digit codes | only near "OTP", "code", "verification" |
| Contact | phone numbers, emails | patterns, plus a phone label for numbers that could be references |
| Address | "12, MG Road", "Flat 302", postcodes, lines under *Deliver to* / *Address* | house number + street word, postcodes, labels (+ the on-device model in the standard app) |
| Face | photos of people | ML Kit face detection (off by default: chats are full of profile photos) |
| QR | payment QR codes and barcodes | ML Kit barcode scanning |

A value found once is hidden **everywhere** it appears in the image (receipts often repeat your
name or ID in a remark line). Amounts and transaction numbers stay visible by default (a payment
receipt is usually shared to show them); turn them on in Settings if you want them hidden.

## Privacy

- **Everything runs on the phone.** Images never leave it. No accounts, no analytics, no crash
  reporters.
- **Masks that can't be undone.** Real blur and pixelation can be read back (tools like
  Unredacter do it). Pick a style (solid black, labelled, safe mosaic, frosted, marker, or erase):
  each one replaces the covered pixels completely. The mosaic and frosted looks are drawn from a
  random pattern, never from the hidden text, and the image is re-encoded.
- **Hidden photo data removed.** Every output is re-encoded and checked for EXIF, location and
  text metadata; if any were found, the image would not be shared.
- **Originals are deleted** as soon as you share or leave. History (optional) keeps only the
  covered copy.
- The standard app downloads one thing, once: Google's on-device address model (ML Kit entity
  extraction). The airgapped app has no internet permission, and its build fails if a library
  tries to add one.

## How well it works

Measured on a **Realme 12x** (6 GB RAM, Android 16) with the release build, on 120 made-up
screenshots of 8 kinds (bank apps, cards, chats, deliveries, EU banks, ID cards, OTP messages,
fee receipts). Every 5th image was held out and never looked at while tuning.

| | Found (recall) | Correct boxes (precision) | Details missed (leak rate) | Time per image |
|---|---|---|---|---|
| All 120 screenshots | **99.8%** (412 of 413 details) | 97.7% | 0.2% | 0.6 s |
| Held-out 24 only | 100% | 97.7% | 0% | 0.6 s |

By kind: cards, accounts, names, OTPs, contacts and addresses 100%; IDs 98.7% (the one miss).
Raw results: [`tools/testset/results_realme12x_6gb.csv`](tools/testset/results_realme12x_6gb.csv).
An earlier run of the airgapped build (105 screenshots, before names were added) found 97.1% on the
tuning set and 100% on the held-out set, with no wrong boxes: [`results_realme12x_6gb_airgapped.csv`](tools/testset/results_realme12x_6gb_airgapped.csv).

**Built for 4 GB and 6 GB phones.** One `PerformanceBudget`, picked from the phone's RAM, decides
how big images may be, how many ML models run at once and how many previews stay in memory.
Several screenshots are processed one at a time. No `largeHeap`, no image libraries, R8 shrinking,
per-ABI APKs (about 20 MB). On the Realme 12x the whole flow ran with 2–3% late frames at 120 Hz.

## Design

The look is called *the redaction desk*: paper-like surfaces, ink-black masks, one deep "safe"
green. Headlines use [Schibsted Grotesk](https://github.com/schibsted/schibsted-grotesk), a
typeface made for a news publisher (OFL licence, bundled). The one memorable moment is on the
review screen: the scan line, then the boxes stamping in one by one with a light vibration tick,
the count rolling up, and the Share button answering "ready". Everything else stays quiet.
Motion respects the system *Remove animations* setting, and every screen works in light and dark.

The design rules live in [`.claude/skills/sharesafe-ui/SKILL.md`](.claude/skills/sharesafe-ui/SKILL.md).

## Build it yourself

Requirements: JDK 17 (Android Studio's bundled JBR is fine) and Android SDK 37. A 2026 Android
Studio opens the project (AGP 9.5), or use the command line:

```sh
./gradlew :core:domain:test            # 265 unit tests for every detector, a few seconds on the JVM
./gradlew installStandardDebug         # or installAirgappedDebug
./gradlew assembleStandardRelease      # APKs in app/build/outputs/apk/standard/release
```

Release builds are signed with your upload key when `keystore.properties` exists in the project root
(gitignored: `storeFile`, `storePassword`, `keyAlias`, `keyPassword`); otherwise with the debug key,
which installs for testing but is not accepted by Google Play. `./gradlew bundleStandardRelease`
builds the `.aab` for Play.

The test set is generated, not collected: `tools/testset/screens.html` draws fake screens with
labelled values and `tools/testset/generate.ps1` renders them in headless Chrome. Push them to the
phone, then open Settings → Developer → Benchmark → Run, and export the CSV.

```sh
powershell tools/testset/generate.ps1 -PerType 15
adb push tools/testset/out/. /data/local/tmp/bench/
adb shell "run-as com.shivamraj.sharesafe sh -c 'mkdir -p files/benchmark && cp /data/local/tmp/bench/* files/benchmark/'"
```

### How detection works

```
decode (memory-capped) → OCR (ML Kit, bundled) → TextIndex (text ↔ pixel boxes)
   → [checksum, label and layout detectors  +  ML Kit entities]  ∥  [faces + QR codes]
   → repeated values → merge → your settings → review → solid masks → PNG → share
```

### Project structure

```
core/domain/        pure Kotlin module (no Android): every detector, TextIndex, merging,
                    policy, performance budget, benchmark metrics, and their unit tests
app/
  data/             ML Kit engines, image decode / mask / encode, Room history, DataStore settings
  di/               Hilt modules
  ui/navigation/    destinations, back stack, shared-element transitions
  ui/<feature>/     home, review, history, settings, onboarding, benchmark: screen + ViewModel
  ui/components/    shared blocks, motion pieces (scan line, rolling number), illustrations
  ui/theme/         colours, type, shapes, spacing, motion tokens
docs/PRD.md         the product spec the app was built from
tools/testset/      fake screenshot generator and benchmark results
```

## Limits

- Handwriting and very small or stylised text may not be read. Use *Draw box*.
- Names are found only next to a label (*Name*, *Father Name*…), never guessed from free text.
- Huge camera photos are reduced in size on 4 GB phones; the app tells you when it happens.

## Ideas for later

More region packs (UK NI number, Canadian SIN, Brazilian CPF), a Quick Settings tile ("Redact last
screenshot"), Hindi (Devanagari) text recognition as an optional download, an on-device language
model for unlabelled details on high-end phones, and a baseline profile for faster first runs.

## Stack

Kotlin 2.4 · Jetpack Compose (Material 3) · Hilt · Room · DataStore · Coroutines · ML Kit ·
AGP 9.5 / Gradle 9.9
