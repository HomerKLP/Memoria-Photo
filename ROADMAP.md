# Roadmap

## Open, most important first

1. **Video compression.** No visible loss, not lossless. HEVC re-encode with Media3 Transformer and the hardware encoder: keep resolution and frame rate, lower the bitrate within a safe range. Keep date, GPS and rotation. Keep the original until the user approves the result (a preview with the size saved). Skip videos that are already small. Later: auto mode, compress new videos at night while charging (opt-in), AV1 where a hardware encoder exists.
2. **Move to Android's standard architecture** (Google's app architecture guide), with no behavior change:
   - **Screen** (Compose) only draws and reports taps.
   - **ViewModel**, one per screen: screen state and actions.
   - **Repository**: reads and writes data, lives as long as the app (`PeopleRepository`, `LibraryRepository`).
     Use cases only for logic several ViewModels share.
   - **Navigation 3** shows the open screens and gives each ViewModel its screen's lifetime.
   - **Folders by feature**: `ui/<feature>/`, `ui/common/`, `data/`, `ml/`. `MainActivity`, `ViewActivity`, `AppLog`, `Updates` and the workers
     stay in `app.memoria`: the manifest, WorkManager and the phone's "open with" choice know them by name.

   Order, one step per commit:
   1. Folders: done 2026-12-24. Files that mix a screen and its data sit in `ui/` until step 3 splits them.
   2. Navigation 3: done 2026-12-24 (`Screens` in `MainActivity.kt`). The viewer stays an overlay, not a screen in the stack.
   3. One screen at a time to ViewModel + repository. Done: People, Library, Help recognize, Albums (with Videos),
      Places, Categories, Search, the Photos timeline, Favorites. Next: the rest of Photos, in a few commits (Trash, similar
      photos, select mode's `rememberPick`, New album's picker, `viewerEdits`). Then a person's photos (`PersonDetail`), Settings, the Locked
      folder, and the viewer's Details panel and Move to album sheet. Pattern to copy: `ui/places/PlacesViewModel.kt`.
   4. `ViewerViewModel` drops its "session" number: each opening of the viewer gets its own ViewModel lifetime, also in
      `ViewActivity`. An activity made again must still keep the viewer's list and pending answer.
   5. Regenerate the baseline profile on the emulator (the file is from 2026-10-23), then check cold start with
      `make perf`. No release between step 1 and this one.
3. **Free text search** ("beach at sunset") with an on-device CLIP-style model (SigLIP2's text side; English and Russian).
4. **Media file matrix**: one tiny made-up file for every kind of photo and video a phone library can hold, each run through the app's real code on the emulator, so a format bug shows up without the phone. Kinds, checks and tools: `docs/media-matrix.md`.
5. **Sound the phone cannot decode** (AC-3, E-AC-3, DTS, in some `.mkv` and camcorder files) plays silent with no word today. Tell the user; design first.
6. **Load time in `make perf`:** ms from opening a screen until its data shows (Person, Details, the viewer's sharp photo), like the cold start's timeline time. Library and People are done.
7. **Strings in `res/values/strings.xml`,** with `pluralStringResource` for counts. All UI text is in Kotlin now and plurals are English only, so the app can't be translated. Cheaper before more screens are built.
8. **Place name in the day header** (mockup "Photos": `Sun, 28 Sep` + the town, muted). Offline geocoding is done (`photo.town`), so this only reads it into the header. Photos only; videos have a town since 2026-11-07, so they could come later.
9. **Search: two people at once, and a results grid** instead of one list of hits.
10. **Places redesign**: a new Places screen with its own grouping (the spot and big-city questions below feed it), a custom icon in Details for a known kind of place (beach, mountains, city, …), maybe a screen for popular places.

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

- Map of photos by GPS (offline map tiles, or tiles fetched when online).

## Open questions

- Photos months: a month with 1 or 2 photos is built as 1 whole or 2 halves, and a month of twins also gets 1. Chat images with an EXIF date can still cover a month. Fine as is?
- Media matrix size: the 8K video and the 108 / 200 MP photos may be MBs even in solid colour. Commit them, make them on the emulator at test time, or keep them out of git and run them only on the Mac's emulator?
- A slow-motion clip (120 or 240 fps with the camera's slow-motion flag): play it slowed like the phone's gallery, or at real speed as today?
- Sound the phone cannot decode: where and how to say it (a line on the player, the card, a toast)?
- Spots inside places: what to call them, where offline names come from (GeoNames lakes, parks, peaks; OpenStreetMap; or the user names a cluster of photos), and which town a spot outside town limits joins. Bench (`bench/places.py`): the nearest town of 1000+ is right; the nearest town of 15000+ sends resort and lake towns 13-22 km away.
- Districts of very big cities: GeoNames lists some as their own towns (district seats), so a few photos get a district tile instead of the city's. Maybe a big city takes every place within a radius that grows with its population.
