# Roadmap

## Open, most important first

1. **Video compression.** No visible loss, not lossless. HEVC re-encode with Media3 Transformer and the hardware encoder: keep resolution and frame rate, lower the bitrate within a safe range. Keep date, GPS and rotation. Keep the original until the user approves the result (a preview with the size saved). Skip videos that are already small. Later: auto mode, compress new videos at night while charging (opt-in), AV1 where a hardware encoder exists.
2. **Free text search** ("beach at sunset") with an on-device CLIP-style model (SigLIP2's text side; English and Russian).
3. **Media file matrix**: one tiny made-up file for every kind of photo and video a phone library can hold, each run through the app's real code on the emulator, so a format bug shows up without the phone. Kinds, checks and tools: `docs/media-matrix.md`.
4. **Sound the phone cannot decode** (AC-3, E-AC-3, DTS, in some `.mkv` and camcorder files) plays silent with no word today. Tell the user; design first.
5. **Load time in `make perf`:** ms from opening a screen until its data shows (Person, Details, the viewer's sharp photo), like the cold start's timeline time. Library and People are done.
6. **Strings in `res/values/strings.xml`,** with `pluralStringResource` for counts. All UI text is in Kotlin now and plurals are English only, so the app can't be translated. Cheaper before more screens are built.
7. **Place name in the day header** (mockup "Photos": `Sun, 28 Sep` + the town, muted). Offline geocoding is done (`photo.town`), so this only reads it into the header. Photos only; videos have a town since 2026-11-07, so they could come later.
8. **Search: two people at once, and a results grid** instead of one list of hits.
9. **Places redesign: a drawn scene for famous places** (mockup `#places-all`, `#place-paris`, `#place-bangkok`; drawing code `ui/places/Scene.kt`). About 100 cities and resorts get a scene first; every other town gets none and keeps its photos. One scene per town, the same for everybody.
   Done: 95 places (75 cities, 20 resorts) with their tags in `app/src/main/assets/scenes.tsv`, drawn in Kotlin (`Scene.kt`, `SceneParts.kt`, `Landmarks.kt`), straight to the screen. `make test T='*SceneTest'` writes them all to `testdata/out/scenes.png` and fails if one differs from its approved fingerprint (`scene_hashes.txt`).
   The Places list is built: the latest place, then the towns in 2 columns (`PlaceCard.kt`, its rule is `latestVisit` in `data/Places.kt`).
   The Place page is built: the scene, years and people on top (`PlaceHero.kt`), and a bar that turns solid.
   Next: check the scrolling and a scene's build time on a release build (`scene built in` in the log; 3 to 10 ms on the debug build, 22 ms for the first one).
   Also open: an icon in Details for a known kind of place (beach, mountains, city, …), and the spot and big-city questions below.

## Later

- **Index read-ahead two photos deep.** The loop waits ~44 ms a photo for the next decode, ~3 min of a full run. That wait may be part of why the phone stays cool, and adaptive indexing now watches the heat (2026-12-16), so this is unblocked. ~10 lines, +1.6 MB.
- **Editor**, postponed 2026-12-02 (the design was in the mockup, `#page-editor`, until commit b008b5a; get it back from git). Opens from Viewer > More > Edit, always dark. Save writes a copy only. v1: crop (free, original, 1:1, 4:3, 16:9), rotate 90°, flip, straighten ±45°, reset; keep date and GPS. An `ACTION_EDIT` filter, so other apps' Edit opens it. v2: brightness, contrast, warmth, saturation, auto-fix; video trim (Media3 Transformer, shared with compression); blur faces (the face boxes are there); markup (pen, text). Other edits open in another app (More > Edit in…). Skip: filters, AI erase.
- Google Takeout import: copy photos not already on the phone, dates from the JSON, skip duplicates. Plan: `docs/library-unification.md`.
- Names from Takeout: match Google's people tags to our people (photos with one tag and one face, then a majority vote per person, like `bench.py eval`).
- Setting: photos needed to make a person (today 6, hardcoded in `groupFaces` and `groupPets`). Easy: a `minPhotos` parameter, a change runs one full regroup, no re-index. Open: does a named person under a raised number keep its name; one number for people and pets, or two. Mockup first.
- Setting: change the app's fonts (today the bundled Onest). Pick a pair in Settings; mockup first.
- Rename an album.
- "On this day" memories.
- Duplicates finder: exact copies, burst shots, very similar shots; keep the best one (sharpest, open eyes, best faces), deleting the rest needs the user's OK.
- Blurry and bad photo cleanup.
- NPU as an opt-in download: Qualcomm's libs were removed on 2026-12-15 (60% of the APK, closed, wrong results on some phones; `decisions.md`). Idea: the user downloads only their chip's lib (HTP V69 to V81, 8 Gen 1 to 8 Elite Gen 5), as the models are. The test phone gets ~35% less model time (66 ms against 103 ms a photo). Needs a lib pack per chip, a download step and a phone for each chip; only V79 is checked. MediaTek and Samsung NPUs work the same way (LiteRT packages, Dimensity 7300-9500, Exynos 2500 and 2600).
- Detector swap to YOLO11s-pose face (half the size, likely ~2x less compute, `docs/face-pipeline.md`). Bench it on the same photos; if it finds as many faces, replace YOLOv5m. Needs a new Kotlin decode (no anchors).
- Optional: OCR, so search finds the text inside documents, receipts and screenshots. Runs only on photos the tagger marks as one; an open model, no ML Kit.
- Be a photo picker for other apps (`ACTION_PICK` / `GET_CONTENT`). Open with from other apps is done (2026-11-26).
- Target Android 17 (`targetSdk` 36 to 37). Checked 2026-12-20: none of its new rules for apps targeting it touch our code. Then drop `OldTargetApi` from `app/lint-baseline.xml`, run `make check` and every emulator test.

## Ideas

- Map of photos by GPS (offline map tiles, or tiles fetched when online). Checked 2026-12-24: open-source options are osmdroid 6.1.20 (Apache 2.0, 0.9 MB AAR, raster tiles and offline MBTiles) and MapLibre Android 11.11.0 (BSD-2, 15.5 MB AAR before per-ABI native code). Closed SDKs (Google Maps, Mapbox) are not an option.

## Open questions

- Photos months: a month with 1 or 2 photos is built as 1 whole or 2 halves, and a month of twins also gets 1. Chat images with an EXIF date can still cover a month. Fine as is?
- Media matrix size: the 8K video and the 108 / 200 MP photos may be MBs even in solid colour. Commit them, make them on the emulator at test time, or keep them out of git and run them only on the Mac's emulator?
- A slow-motion clip (120 or 240 fps with the camera's slow-motion flag): play it slowed like the phone's gallery, or at real speed as today?
- Sound the phone cannot decode: where and how to say it (a line on the player, the card, a toast)?
- Spots inside places: what to call them, where offline names come from (GeoNames lakes, parks, peaks; OpenStreetMap; or the user names a cluster of photos), and which town a spot outside town limits joins. Bench (`bench/places.py`): the nearest town of 1000+ is right; the nearest town of 15000+ sends resort and lake towns 13-22 km away.
