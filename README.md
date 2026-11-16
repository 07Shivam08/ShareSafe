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

`domain/` is plain Kotlin with 180+ unit tests (`./gradlew testStandardDebugUnitTest`).

## Results (fill in with real runs)
Generate the fake test set, push it to the phone, then Settings → Benchmark → Run → Export CSV.

| Device (year, RAM) | Flavour | Time / image | Recall | Precision | Leak rate | False masks / image |
|---|---|---|---|---|---|---|
| … | standard | … | … | … | … | … |
| … | airgapped | … | … | … | … | … |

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
adb push tools/testset/out/. /sdcard/Android/data/com.sharesafe.app/files/benchmark/
```

## Limits, stated honestly
- Handwriting and very small or stylised text may not be read by OCR. Use "Draw box" on the review screen.
- Names and dates of birth are not detected automatically yet (planned: on-device LLM, see `IDEAS.md`).
- Addresses need the entity model (standard flavour); the airgapped build can't find them on its own.
- Huge camera photos (> 16 MP on 4 GB phones) are reduced in size to fit in memory; you're told when it happens.

## Stack
Kotlin 2.4 · Jetpack Compose (Material 3) · Hilt · Room · DataStore · Coroutines · ML Kit · AGP 9.5 / Gradle 9.9
