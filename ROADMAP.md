# Roadmap

## Open, most important first

1. **Photos grid: pinch to resize** (built 2026-12-11, months and years checked on the phone, the pinch not yet). Levels: days, months, years (`Periods.kt`, mockup `#photos-months` and `#photos-years`): one collage tile each, 3 covers (real photos first: an EXIF date and not in a Screenshots folder, then videos; favorite, then the tagger's "nice" score, then the newest; other subject tags first, no twins by vector, see `Periods.kt`). Two fingers together zoom out, apart zoom in, one level per pinch. The grid follows the fingers, a new level crossfades in, the scale springs back to 1 (`MotionSpec.settle`), and the month at the top stays in view. A tile tap zooms in too. To check by hand: the feel of the thresholds (0.8 out, 1.25 in), the pager never sliding on a pinch, and `make perf` on a release build (the grid now sits in a `Crossfade` and a `graphicsLayer`). Open: a month with 1 or 2 photos (built as 1 whole or 2 halves; a month of twins also gets 1). Chat images that carry an EXIF date can still cover a month.
2. **Video compression.** No visible loss, not lossless. HEVC re-encode with Media3 Transformer and the hardware encoder: keep resolution and frame rate, lower the bitrate within a safe range. Keep date, GPS and rotation. Keep the original until the user approves the result (a preview with the size saved). Skip videos that are already small. Later: auto mode, compress new videos at night while charging (opt-in), AV1 where a hardware encoder exists.
3. **Free text search** ("beach at sunset") with an on-device CLIP-style model (SigLIP2's text side; English and Russian).
4. **Media file matrix** (planned 2026-11-13, not started): one tiny made-up file for every kind of photo and video a phone library can hold, each run through the app's real code on the emulator, so a format bug shows up without the phone. Kinds, checks and tools: `docs/media-matrix.md`.
5. **R8 on release builds:** `isMinifyEnabled = true` in `buildTypes.release` (`app/build.gradle.kts`, beside the signing config). Release ships 24.6 MB of unshrunk dex, and Compose expects R8 (smaller APK, faster start). LiteRT calls Java from native code, so add keep rules and check an index run (CPU, GPU and NPU) on the phone. Keep each release's mapping file to read crash traces.
6. **Sound the phone cannot decode** (AC-3, E-AC-3, DTS, in some `.mkv` and camcorder files) plays silent with no word today. Tell the user; design first.
7. **Load time in `make perf`:** ms from opening a screen until its data shows (People, Person, Details, the viewer's sharp photo), like the cold start's timeline time. Library is done (2026-11-05).
8. **Strings in `res/values/strings.xml`,** with `pluralStringResource` for counts. All UI text is in Kotlin now and plurals are English only, so the app can't be translated. Cheaper before more screens are built.
9. **Regenerate the baseline profile** on the emulator (the file is from 2026-10-23 and the code changed a lot), then check cold start with `make perf`. Cold start is ~30 ms up since 2026-11-04, cause unknown (`bugs.md`).
10. **Place name in the day header** (mockup "Photos": `Sun, 28 Sep` + the town, muted). Offline geocoding is done (`photo.town`), so this only reads it into the header. Photos only; videos have a town since 2026-11-07, so they could come later.
11. **Search: two people at once, and a results grid** instead of one list of hits.
12. **Design audit fixes** (2026-12-11). Dark `background` and `surface` are pure black (`Theme.kt:94`): soften or keep. Two shadows are black, not tinted (`Ui.kt:545`, `Ui.kt:688`). `accent` on `accent-soft` is 4.09:1 in light, under 4.5. The mockup draws 179 icon buttons at 34 px against the 48 dp rule: the app's `IconButton` is 48 dp, so check custom `clickable`s. Spacing of 6, 10, 14 and 22 appears about 2,000 times in the mockup and 90 in Compose: keep steps of 4, or allow 2. Tabular digits exist only on the player time. Five sheet thumbnails in the mockup break concentric corners (10, want 13 to 14). Then check the app's animations against the Motion rules.

## Later

- **Editor**, postponed 2026-12-02 (the design was in the mockup, `#page-editor`, until commit b008b5a; get it back from git). Opens from Viewer > More > Edit, always dark. Save writes a copy only. v1: crop (free, original, 1:1, 4:3, 16:9), rotate 90°, flip, straighten ±45°, reset; keep date and GPS. An `ACTION_EDIT` filter, so other apps' Edit opens it. v2: brightness, contrast, warmth, saturation, auto-fix; video trim (Media3 Transformer, shared with compression); blur faces (the face boxes are there); markup (pen, text). Other edits open in another app (More > Edit in…). Skip: filters, AI erase.
- Google Takeout import: copy photos not already on the phone, dates from the JSON, skip duplicates. Plan: `docs/library-unification.md`.
- Names from Takeout: match Google's people tags to our people (photos with one tag and one face, then a majority vote per person, like `bench.py eval`).
- Setting: photos needed to make a person (today 6, hardcoded in `groupFaces` and `groupPets`). Easy: a `minPhotos` parameter, a change runs one full regroup, no re-index. Open: does a named person under a raised number keep its name; one number for people and pets, or two. Mockup first.
- Setting: change the app's fonts (today the bundled Onest). Pick a pair in Settings; mockup first.
- First-run hint on Library about the models download.
- Rename an album.
- "On this day" memories.
- Duplicates finder: exact copies, burst shots, very similar shots; keep the best one (sharpest, open eyes, best faces), deleting the rest needs the user's OK.
- Blurry and bad photo cleanup.
- Pets in Backup (Export / Import face data).
- Index: no extra decoding. Today a photo with faces is decoded twice (640 to detect, full size for the vectors); pets would add a crop per box. Goal (the user's call, 2026-10-29): one small decode for every detector, then cut faces and pets from the original with a region decode (`ImageDecoder.setCrop`), the same code for both. The first try saves 10-25% of a run but risks silent vector drift, so measure first.
- NPU on other Snapdragon chips: the APK ships the NPU libs for HTP V69 to V81 (8 Gen 1 to 8 Elite Gen 5) and picks the one that fits. Only V79 is checked (the test phone); others need a phone. V68 (888) is left out: no fp16 on its NPU.
- NPU on MediaTek and Samsung: add LiteRT's NPU packages (Dimensity 7300-9500, Exynos 2500 and 2600), check the APK size, test on a phone with each chip. Until then they run on the GPU (detect 52 ms per photo).
- Detector swap to YOLO11s-pose face (half the size, likely ~2x less compute, `docs/face-pipeline.md`). Bench it on the same photos; if it finds as many faces, replace YOLOv5m. Needs a new Kotlin decode (no anchors).
- Optional: OCR, so search finds the text inside documents, receipts and screenshots. Runs only on photos the tagger marks as one; an open model, no ML Kit.
- Be a photo picker for other apps (`ACTION_PICK` / `GET_CONTENT`). Open with from other apps is done (2026-11-26).

## Ideas

- Map of photos by GPS (offline map tiles, or tiles fetched when online).

## Open questions

- Media matrix size: the 8K video and the 108 / 200 MP photos may be MBs even in solid colour. Commit them, make them on the emulator at test time, or keep them out of git and run them only on the Mac's emulator?
- A slow-motion clip (120 or 240 fps with the camera's slow-motion flag): play it slowed like the phone's gallery, or at real speed as today?
- Sound the phone cannot decode: where and how to say it (a line on the player, the card, a toast)?
- Spots inside places: what to call them, where offline names come from (GeoNames lakes, parks, peaks; OpenStreetMap; or the user names a cluster of photos), and which town a spot outside town limits joins. Bench (`bench/places.py`): the nearest town of 1000+ is right; the nearest town of 15000+ sends resort and lake towns 13-22 km away.
- Districts of very big cities: GeoNames lists some as their own towns (district seats), so a few photos get a district tile instead of the city's. Maybe a big city takes every place within a radius that grows with its population.
