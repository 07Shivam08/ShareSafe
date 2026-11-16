# PRD: ShareSafe, an on-device screenshot redactor (Android)

**Working name:** ShareSafe (rename it if you like)
**Owner:** Shivam Raj
**Platform:** Android (Kotlin, Jetpack Compose)
**Status:** Ready to build
**How to use this document with Claude:** put this file in the repo as `docs/PRD.md`. Start every Claude session with: *"Read docs/PRD.md and CLAUDE.md. We are on Phase N. Do only Phase N."*

---

## 1. One-line summary

Before you send a screenshot, share it to ShareSafe first. On the phone, with nothing uploaded, it finds account numbers, card numbers, IDs, OTPs, phone numbers, emails, addresses, faces and payment QR codes, covers them with solid masks, removes hidden photo data, and passes the clean image on to WhatsApp (or wherever you were sending it).

---

## 2. Why this project exists (read this first)

### 2.1 The problem
People share screenshots all day: bank app balances, payment receipts, payslips, delivery details, OTP messages, ID cards. Each one can leak an account number, a card number, a national ID, a home address or a one-time password. Covering them by hand is slow, and people forget.

### 2.2 What already exists (be honest about this in interviews)
- A few small redaction apps: Redactly on Android, several on iOS (Maskr, DAMA, Hidee), and a Chrome extension (ScreenMask).
- Manual markup tools in gallery apps (draw a box yourself).
- **When we checked, no phone maker built automatic redaction into the share flow.** So this isn't a "clone of a famous app" situation. Re-check before publishing anything, as this can change.

### 2.3 What makes this one better (the "thinking" a recruiter should see)
1. **It lives in the share menu.** No new habit: screenshot → Share → ShareSafe → review → it goes to WhatsApp. Most competitors make you open their app and import the image.
2. **Checksums cut false alarms.** A random 16-digit number isn't flagged as a card unless it passes the **Luhn** check; IBANs must pass **mod-97**, US routing numbers the **ABA checksum**, Aadhaar the **Verhoeff** check. This is the difference between a toy and a tool people trust.
3. **Solid masks, never blur.** Blurred or pixelated text can sometimes be recovered. ShareSafe paints solid boxes and re-encodes the image, so the original pixels are gone.
4. **It strips hidden data.** EXIF metadata, including GPS location, is removed from every output.
5. **It's measured.** A labelled test set of ~100 screenshots with a published **leak rate** (sensitive items it missed), precision, and speed on 4 phones.
6. **On-device AI only.** OCR, entity detection, face detection and QR detection all run on the phone (Google ML Kit). Nothing is uploaded, which is the whole point of a privacy tool.

### 2.4 What this proves on the resume
- Real native Android: share intents, FileProvider, bitmap processing, Compose, Room, Hilt, coroutines.
- Practical on-device AI: combining several ML models with exact code rules, the same "AI + plain-code checks" pattern as his production work.
- Security thinking: blur vs. mask, metadata, false positives vs. leaks, and measuring it.

---

## 3. Users and use cases

**Who:** anyone who shares screenshots of financial, personal or work information. Region packs for the **US, EU and India**.

| Screenshot | What should get masked |
|---|---|
| Bank app showing balance and account details | Account number, IBAN / routing number, account holder name (stretch), balance (optional toggle) |
| Card payment receipt | Card number (unless already shown as •••• 1234), email, phone |
| OTP SMS | The OTP code |
| Delivery / order page | Home address, phone number, email, tracking number (optional) |
| Photo of an ID card | ID number (SSN / Aadhaar / PAN / passport no.), face, address, date of birth (optional) |
| UPI / payment QR code | The QR code |
| Chat screenshot | Phone numbers, emails; faces in profile photos (optional) |

**Rule of thumb:** missing a sensitive item (a leak) is much worse than masking something harmless. When in doubt, mask it and let the user un-mask it on the review screen.

---

## 4. Scope

### 4.1 In scope (version 1)
- Receive images from the Android share menu (single and multiple images)
- On-device detection: text (OCR) + entity detection + custom checksum detectors + faces + QR/barcodes
- Review screen: coloured boxes by type, tap to un-mask or re-mask, draw a manual box, toggle a whole category
- Solid masking, EXIF/metadata removal, lossless output
- Forward to any app via the share menu, or save to the gallery
- Settings: region packs (US / EU / India), default categories, mask style
- History of redacted images (stored locally, can be turned off)
- Benchmark and evaluation screen with CSV export

### 4.2 Out of scope (version 1)
- PDFs and videos (good version 2 ideas)
- Automatically watching for new screenshots (version 2: see section 13)
- Cloud anything: no accounts, no uploads, no analytics
- iOS
- Play Store release (blocked for now by Google's 12-tester rule; ship an APK on GitHub Releases)

---

## 5. Functional requirements

### FR1: Share target
- In `AndroidManifest.xml`, register an activity for `ACTION_SEND` and `ACTION_SEND_MULTIPLE` with `mimeType="image/*"`.
- Read the image through `ContentResolver` from the `EXTRA_STREAM` Uri. The read permission is temporary, so copy the image into app cache right away.
- Handle large images safely: decode with `BitmapFactory.Options` (check size first). Screenshots are usually about 1080×2400, which is fine at full size. Downscale only very large photos, and only for detection, never for the output.
- Also allow opening an image from inside the app (photo picker, no storage permission needed).

### FR2: Text detection (OCR)
- **ML Kit Text Recognition v2**, using the *bundled* model so it works offline from the first launch (`com.google.mlkit:text-recognition`). Add the Devanagari model only if the India pack needs Hindi text (optional).
- Keep the structure: blocks → lines → elements (words), each with a bounding box and corner points (text may be rotated in photos).
- Build a **searchable line string with character offsets mapped back to word boxes**, so any regex match on the text can be turned into exact pixel boxes. This mapping is the core piece of engineering. Write unit tests for it.

### FR3: Entity detection (AI)
- **ML Kit Entity Extraction** (on-device) on the OCR text. It detects addresses, emails, phone numbers, payment cards, IBANs, money amounts, URLs, dates and tracking numbers.
- Its model downloads once per language (a few MB) on first use. Show a one-time "Preparing offline models…" step. After that, everything works offline.
- Treat ML Kit results as **candidates**. They still go through FR4's checks.

### FR4: Custom detectors with checksums (plain code)
All of these are plain Kotlin in `domain/` with heavy unit tests:

| Detector | Pattern | Validation |
|---|---|---|
| Payment card | 13–19 digits, spaces/dashes allowed | **Luhn** check; skip if already masked (•••• / XXXX) |
| IBAN (EU) | country code + 2 check digits + up to 30 alphanumerics | **mod-97 = 1**, and length matches the country |
| US routing number | 9 digits near "routing", "ABA", "RTN" | **ABA checksum** (weights 3-7-1) |
| US SSN | `AAA-GG-SSSS` | not 000/666/9xx area, not 00 group, not 0000 serial |
| Aadhaar (India) | 12 digits, often in groups of 4 | **Verhoeff** check, first digit not 0 or 1 |
| PAN (India) | `ABCDE1234F` | format rules |
| IFSC (India) | `ABCD0XXXXXX` | format rules |
| UPI ID | `name@bank` (not an email domain) | known handle list + format |
| Bank account number | 9–18 digits | **only near keywords**: "A/c", "Account", "Acct", "Konto", "Conto" |
| OTP | 4–8 digits | **only near keywords**: "OTP", "code", "verification", "one-time", "do not share" |
| Passport / ID numbers | per region | near keywords: "Passport", "ID No", "Document" |

- **Keyword proximity:** a keyword counts if it's on the same line or the line above (screenshots often put the label above the value). Make the distance configurable and test it.
- **Partial masking is already done:** if the number shows as `**** **** **** 1234`, don't flag it.
- **Merge overlapping detections** (e.g. ML Kit says "payment card" and the Luhn detector agrees), so there's one box with the stronger label.

### FR5: Faces and codes (AI)
- **ML Kit Face Detection** (on-device): optional faces category, off by default in chats and on by default for ID-card photos (stretch: use the "looks like an ID card" hint from FR6).
- **ML Kit Barcode Scanning:** mask QR codes and barcodes. Payment QR codes (UPI `upi://`, EPC/SEPA QR) are **always** masked; others follow the setting.

### FR6: Stretch: label understanding with an on-device LLM
Only after version 1 works. Many screenshots show `Name: Rahul Sharma` or `Date of birth: 12/03/1999`. Regex can't tell which names are sensitive. On phones that support it, use **Gemini Nano** (ML Kit GenAI Prompt API) or a small **Gemma** model to classify "label → value" pairs as sensitive or not. It must:
- run only on capable phones (check availability and RAM), with the rest of the app working without it
- only **add** masks, never remove ones the code found
- be measured separately in the benchmark (leak rate with vs. without the LLM)

### FR7: Review screen
- Show the image with **coloured boxes by type** (legend: card, account, ID, OTP, contact, address, face, QR).
- Tap a box to toggle it (masked / not masked). Long-press for details: what was detected and why (e.g. "Card number · passed Luhn check").
- Draw a manual box with a finger for anything that was missed.
- Category chips at the top: turn all phone numbers off in one tap, and so on.
- Big **"Share safely"** button, plus "Save to gallery".
- For multiple images: swipe between them, and share all at once.

### FR8: Masking and output
- Copy to a mutable bitmap, then paint **solid rectangles** (or the rotated polygon for rotated text) with a few pixels of padding.
- Mask style options: solid black, solid brand colour, or solid with a small label like `CARD` / `OTP`.
- Encode as **PNG** (lossless, so no JPEG artefacts around the masks). Re-encoding from the bitmap drops the original EXIF. **Add a unit test that reads the output with `ExifInterface` and confirms there's no GPS data or other metadata.**
- Write to app cache and share through **FileProvider** with `FLAG_GRANT_READ_URI_PERMISSION` and an `Intent.createChooser`.
- Save to gallery through `MediaStore` (no storage permission needed on modern Android).
- Delete cached originals after sharing. The **original image is never kept** unless the user turns history on.

### FR9: History (local, optional)
- Room table: id, created_at, detection counts by type, masked image path. **Never the original.**
- A setting turns history off entirely, plus a "Clear history" button.

### FR10: Settings
- Region packs: US, EU, India (more than one can be on).
- Default category toggles.
- Mask style.
- "Detection details" on/off (developer view showing the reason for each box).

### FR11: Privacy guarantees (and proving them)
- No accounts, no analytics, no crash-reporting SDKs that upload data.
- **Airgapped build flavour:** remove the `INTERNET` permission entirely (use `tools:node="remove"` in the manifest, since some libraries add it through manifest merging). In this flavour, ML Kit Entity Extraction can't download its model, so it relies on OCR plus the custom detectors (FR4). The benchmark reports both flavours, so the trade-off is visible.
- The README states exactly what the normal flavour downloads (the ML Kit entity model, once) and that no images ever leave the phone.

### FR12: Benchmark and evaluation screen
- Runs the labelled test set (section 8) through the full pipeline on the current phone.
- Shows and exports a CSV with these columns:
  - device model, Android version, RAM
  - time per image: OCR, entity detection, custom detectors, faces/QR, total
  - per category: **recall** (share of real sensitive items found), **precision** (share of masks that were really sensitive)
  - **leak rate** (sensitive items left visible)
  - false masks per image
- Saved to Downloads so it can be pulled with `adb pull`.

---

## 6. Non-functional requirements

| Area | Target (measure, then report honestly) |
|---|---|
| Time from share to review screen, mid-range phone | under ~1.5 s for a normal screenshot |
| Leak rate on the test set | as low as possible, under 5% as a first target |
| Works offline | 100% after the one-time model download (airgapped flavour: always) |
| APK size | under ~40 MB |
| Main thread | never blocked; detection runs on `Dispatchers.Default` |
| Original images | never stored, never uploaded |

These numbers are starting guesses. **Publish the real ones**, even if they're worse.

### 6.1 Low-RAM phones (4 GB and 6 GB must feel smooth)

The app must run smoothly on phones with 4 GB or 6 GB of RAM, not just flagships. How:

| Rule | Why |
|---|---|
| `PerformanceBudget` picks a tier from total RAM: LOW (< 4.5 GiB reported, i.e. 2–4 GB phones and Android Go), MID (6 GB), HIGH (8 GB+). Every memory-hungry step reads its limits from it. | One place to tune; testable in plain Kotlin. |
| LOW tier runs ML models one at a time; MID two; HIGH three. | Each ML Kit model holds its own native buffers. |
| Detection bitmap capped at 5 / 6 / 8 MP (enough for a full 1440×3200 screenshot on every tier). Very tall scrolling screenshots are analysed in strips via `BitmapRegionDecoder`, one strip in memory at a time. | Text keeps its real size; memory stays flat. |
| Previews are hardware bitmaps (GPU memory) when possible; only the visible page is composed. | Review screen stays light even with 10 images. |
| Output: one mutable full-size copy, masked in place, PNG-encoded, recycled. Capped at 16 / 24 / 50 MP — screenshots are never affected; only huge camera photos are reduced, and the user is told. | This is the one intentional exception to "never downscale the output". |
| Multiple images: copied first, then analysed and rendered one at a time. | Peak memory = one image, whatever the count. |
| ML clients are released on `onTrimMemory` and recreated on demand. | The app gives memory back when it goes to the background. |
| On LOW tier, face detection is skipped unless the user turned the Face category on. | Saves a model load and ~100 ms. |
| R8 + resource shrinking, ABI splits for release, no icon/image libraries, Compose baseline profiles via `profileinstaller`. | Smaller APK, fewer classes in RAM, faster cold start. |

The benchmark CSV records RAM and tier, so the results table shows real numbers for a 4 GB and a 6 GB phone.

---

## 7. Architecture

```
ui/ (Compose + ViewModels)
  ShareReceiverActivity · Review · History · Settings · Benchmark
domain/ (plain Kotlin, no android.* imports, fully unit-tested)
  TextIndex            (line text + char offsets → word boxes)
  detectors/           Luhn, Iban, AbaRouting, Ssn, Aadhaar(Verhoeff), Pan, Ifsc,
                       UpiId, AccountNumber, Otp, KeywordProximity
  DetectionMerger      (dedupe, merge, pick the strongest label)
  Policy               (region packs + category defaults → what gets masked)
data/
  ml/  OcrEngine (ML Kit Text) · EntityEngine (ML Kit Entity) ·
       FaceEngine · BarcodeEngine · (stretch) LabelLlm
  ImageIO (decode, mask, PNG encode, EXIF check) · Room (history) · Settings (DataStore)
benchmark/
  BenchmarkRunner · Metrics (recall, precision, leak rate) · CsvExporter
```

- MVVM + Clean Architecture, Hilt, Coroutines + Flow, DataStore for settings.
- **Pipeline:** decode → OCR → [entities + custom detectors in parallel] + [faces + QR in parallel] → merge → apply policy → review screen → mask → encode → share.

---

## 8. Test set and evaluation (do not skip this)

This is what makes the project serious instead of a demo.

- **~100 screenshots, all with fake data.** Never commit real personal data.
  - Make fake bank, payment, delivery, chat and ID screens. The easiest way: simple HTML pages with fake details, opened in Chrome on the phone and screenshotted. Claude can generate these pages.
  - Use known **test numbers**: test card numbers that pass Luhn (e.g. `4111 1111 1111 1111`), randomly generated IBANs/Aadhaar numbers that pass the checksum, and some **near-misses that fail the checksum** (these must NOT be masked).
  - Mix of light and dark mode, different fonts and sizes, some rotated phone photos of printed fake documents, some with faces (use AI-generated faces or your own).
- **Labels:** for each image, a JSON file listing every sensitive item, its type and its box. Write them by hand (a simple labelling page Claude can build helps).
- **Matching rule:** a detection counts as correct if it covers ≥ 90% of the labelled box.
- **Metrics per category and overall:** recall, precision, **leak rate**, false masks per image, time per image.
- Run on **4 phones** (old and new), and on both build flavours. Put the table in the README.
- Keep ~20 images aside that you **don't look at while tuning** detectors, and report them separately. Otherwise the numbers are too optimistic.

---

## 9. Build phases (one Claude session per phase)

Each phase ends with: it builds, the tests pass, it was tried on a real phone, and the work is committed.

**Phase 0: Setup**
- New project: Kotlin, Compose, Material 3, min SDK 26 (or 29), latest target SDK. Hilt, Room, DataStore, coroutines, JUnit, Turbine.
- `CLAUDE.md` (section 10). USB debugging, and `adb devices` shows the phone.
- GitHub Actions: build the APK and run unit tests on every push.
- ✅ Done when: Claude can `./gradlew installDebug` an empty app onto the phone.

**Phase 1: Share in, share out**
- Share target activity, copy to cache, display the image, and "Share" re-shares it unchanged through FileProvider. Also "Save to gallery".
- ✅ Done when: from Google Photos, Share → ShareSafe → Share → WhatsApp works, single and multiple images.

**Phase 2: Checksum detectors (pure Kotlin, test-first)**
- Write the tests **first**: valid and invalid examples for every detector in FR4, at least 80 cases in total. Include near-misses.
- ✅ Done when: all tests pass in CI.

**Phase 3: OCR + TextIndex**
- ML Kit text recognition (bundled), plus TextIndex mapping regex matches to pixel boxes. Unit-test the TextIndex with fake OCR data.
- Debug view: draw OCR word boxes on the image.
- ✅ Done when: on a real screenshot, a test card number gets a box exactly over it.

**Phase 4: Masking + output**
- Review screen with boxes, solid masks, PNG output, EXIF removal test, delete originals after sharing.
- ✅ Done when: the shared image has solid masks, and the EXIF test passes.

**Phase 5: ML Kit entities + faces + QR + merging**
- Entity extraction (with the first-run download screen), face detection, barcode scanning, DetectionMerger, region packs and Policy.
- ✅ Done when: a fake bank screenshot gets the account, IBAN, phone, email and QR all masked, with no duplicate boxes.

**Phase 6: Review screen polish**
- Tap to toggle, manual draw, category chips, "why was this masked" details, multiple images.
- ✅ Done when: someone who has never seen the app can fix a missed item without help.

**Phase 7: Test set + benchmark**
- Build the fake screenshot generator pages and the labelling helper, create ~100 labelled images, build the benchmark screen and CSV, and run it on 4 phones and both flavours.
- ✅ Done when: there's a results table with real numbers. **Then go back and fix the worst-performing detectors** and re-run (report before and after).

**Phase 8: Airgapped flavour + privacy check**
- Flavour without INTERNET, verified by inspecting the merged manifest. Check that nothing breaks without entity extraction.
- ✅ Done when: the airgapped APK works end to end with Wi-Fi and mobile data off.

**Phase 9: Polish + ship**
- Icon, onboarding (3 screens: what it does, how to share to it, privacy promise), empty states, error handling.
- README (section 11), a 60–90 s demo video, and a signed release APK on GitHub Releases.
- ✅ Done when: a friend can install it from GitHub and use it with only the README.

**Stretch Phase 10: on-device LLM label understanding (FR6)**, only if everything above is done.

**Rough time:** 3–4 weeks part-time. Phases 3 (TextIndex) and 7 (test set) take the most care. Don't rush them.

---

## 10. Working with Claude: rules for this project

Put this in `CLAUDE.md` at the repo root:

```markdown
# ShareSafe: rules for Claude
- Read docs/PRD.md before any work. Only do the phase I name.
- Kotlin + Jetpack Compose + Hilt + Room + ML Kit. Ask before adding any other big library.
- Everything in domain/ stays plain Kotlin (no android.* imports) and is unit-tested.
- Tests first for every detector and for TextIndex.
- Privacy rules: never upload images, never add analytics/crash SDKs, never keep the original image.
- Masks are solid fills. Never use blur or pixelation as a mask.
- After a change: ./gradlew testDebugUnitTest, then ./gradlew installDebug, then check
  `adb logcat -d | grep -i -E "sharesafe|AndroidRuntime"` for crashes.
- Detection runs on Dispatchers.Default, never on the main thread.
- Never commit real personal data. Test images use fake data only.
- When a build fails, read the full Gradle error and fix the cause, don't guess.
- Commit at the end of each phase with a clear message.
```

**Tips for Shivam:**
- **Keep the phone plugged in over USB with debugging on.** Claude Code can then install the app, read crash logs and test the share flow itself.
- **One phase per session.** Start fresh each time with "We are on Phase N."
- **Make Claude prove it:** "install it, share the test screenshot to it, and show me the logcat."
- **Don't let Claude "simplify" by sending images to a cloud API.** The whole point is that nothing leaves the phone.
- **Understand every detector.** You *will* be asked "how does the Luhn check work?" or "why not just blur?" After each phase, ask Claude: *"explain what we built like I'll be interviewed on it, then quiz me."*

---

## 11. README outline (what recruiters see)

1. **One line + a GIF:** screenshot → Share → ShareSafe → masked → WhatsApp
2. **Before / after image** of a fake bank screenshot
3. **Why it's different:** in the share menu, checksum-verified, solid masks, EXIF stripped, fully on-device
4. **Results table** (real numbers):

   | Device (year, RAM) | Flavour | Time / image | Recall | Precision | Leak rate | False masks / image |
   |---|---|---|---|---|---|---|
   | … | … | … | … | … | … | … |

5. **How detection works:** the pipeline diagram plus one example per detector type
6. **Privacy:** what runs where, what's downloaded once, and the airgapped build
7. **Install:** APK link and first-run steps
8. **Limits, stated honestly:** which categories are weakest, handwriting, very small text

---

## 12. Interview questions he should be ready for

- **"There are redaction apps already. Why build this?"**
  Most make you open their app and import the image, and many just blur. This sits in the share menu, uses checksums so it doesn't flag random numbers, uses solid masks because blur can be reversed, strips location data, and has a measured leak rate.
- **"Why not just blur?"**
  Blur and pixelation keep part of the information, and text can sometimes be reconstructed. A solid fill plus re-encoding removes the original pixels.
- **"How do you avoid masking every number on the screen?"**
  Checksums (Luhn, mod-97, Verhoeff, ABA) and keyword proximity. Then measure precision on the test set.
- **"What if OCR misses something?"**
  The review screen lets the user add a box, the default leans towards masking, and the benchmark reports the leak rate so the weak spots are known.
- **"Why on-device and not a cloud vision API?"**
  A privacy tool that uploads your bank screenshot defeats its own purpose. And it works offline and costs nothing per image.
- **"How did you test it without real personal data?"**
  Generated fake screens with checksum-valid test numbers plus near-misses, labelled by hand, with a held-out set I didn't tune on.

---

## 13. Version 2 ideas (write them in IDEAS.md, don't build yet)
- Notice new screenshots automatically and offer "Contains a card number. Redact before sharing?" (needs photo access; think carefully about privacy and Android 14+ partial photo access).
- PDF redaction (payslips, bank statements).
- More region packs (UK NI number, Canadian SIN, Brazilian CPF, all with checksums).
- The LLM label understanding from FR6, if it wasn't done.
- A Quick Settings tile: "Redact last screenshot".

---

## 14. Draft resume bullets (fill in the real numbers)

> **ShareSafe**, On-Device Screenshot Redactor (Android) | Kotlin, Jetpack Compose, ML Kit (OCR, entity, face, barcode), Room, Hilt
> - Android share-menu app that finds and masks card numbers, bank accounts, IDs, OTPs, addresses, faces and payment QR codes **fully on-device** before an image is shared; strips EXIF/GPS and never stores the original.
> - Combined ML Kit models with checksum-validated detectors (Luhn, IBAN mod-97, ABA, Verhoeff) and keyword proximity, cutting false masks to [X] per image while keeping the leak rate at [Y]%.
> - Evaluated on a [N]-image labelled test set (held-out split) across 4 devices: [Z] ms per image, [R]% recall; shipped an airgapped build with no internet permission.

---

## 15. Risks and what to do

| Risk | What to do |
|---|---|
| OCR misreads digits (0/O, 1/l) so checksums fail | Normalise common look-alikes before checking; if the checksum still fails but keywords are nearby, mask anyway and label it "uncertain" |
| Text in rotated phone photos | Use corner points (polygon masks), not just axis-aligned boxes |
| Too many false masks annoy users | Category chips + per-region packs; measure precision and tune |
| Entity model download fails | The app still works with OCR + custom detectors; show a retry option |
| Some library adds the INTERNET permission back in the airgapped flavour | Check the merged manifest in CI and fail the build if INTERNET is present |
| Scope creep (PDFs, auto-detect screenshots) | Write it in IDEAS.md; finish version 1 first |

---

## 16. Definition of done (version 1)

- [ ] Share → review → masked → forwarded works from Photos, Files and the screenshot preview
- [ ] All FR4 detectors with 80+ unit tests passing in CI
- [ ] Solid masks only; the EXIF/GPS removal test passes; originals never kept
- [ ] ~100-image labelled fake test set with a held-out split committed
- [ ] Benchmark results from 4 phones and both flavours in the README
- [ ] Airgapped flavour verified with no INTERNET permission
- [ ] Signed APK on GitHub Releases + a 60–90 s demo video
- [ ] Shivam can explain every detector and design choice without notes
