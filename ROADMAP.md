# Roadmap

Open-source Android gallery. All photo processing and AI runs on the phone: photos and face data never leave it, the face models download once on first run, no accounts, ads, trackers or analytics. The internet is used only for optional comfort features — map tiles for the photo map, update checks, and that one-time model download — never to upload or analyze photos. Face data stays in a local DB, with export and import for backup.

Released (0.15.0). This file lists open work only, most important first. What is done and why each call was made: `decisions.md` and git.

**Index upgrades:** a new index step (search labels, OCR, video towns) fills in only what an existing index is missing (the catch-up pass in `IndexWorker`). Never re-index from scratch, so names, merges, hidden people, covers and answers stay.

## Open, most important first

1. **Library: each block its own shape** (designed: mockup `#library`, `#library-end`). Albums lead with 112 dp square covers in a row that scrolls sideways (about 3 show), names under them, 4 dp in from the cover edge. Places are 128 x 96 dp tiles (4:3), not lined up with the albums. Categories are 96 x 115 dp photo tiles (5:6) in a row that scrolls sideways too. Heads get an arrow instead of See all. Each row ends with a round 48 dp arrow, no words, that opens the whole list (on albums it sits mid-cover); every item in a row keeps the same height. Design review pass 2 found the 3 identical blocks gave the screen no focus.
2. **Person: photos first** (designed: mockup `#person`, `#person-none`, `#pet`). The Faces strip goes; all faces stay in Change cover. The Unsure faces card becomes one plain row: 3 unsure faces, "Unsure faces / 12 may be Dana", Review. With nothing to review, and on a pet, there is no row and the photos start under the top bar. After the last review, drop the row from the cached data before Person shows again, so the photos do not jump.
3. **Photos without access: the shared empty screen** (designed: mockup `#photos-access`). Icon, "Allow access to your photos", a privacy line and the button, on Photos and Favorites, instead of a plain line. Fixes the bug in `bugs.md`: after two no's Android stops asking and the button does nothing, so it then says Open settings and opens the app's settings page.
4. **Photos grid: pinch to resize.** Levels: days (never fewer than 3 photos a row), pinch out to months, then to years (the top level), with an animation between levels. Month and year views are not in the mockup yet: design first. Pinch must take two-finger moves, or the tab pager slides to Library.
5. **Video compression.** No visible loss, not lossless. HEVC re-encode with Media3 Transformer and the hardware encoder: keep resolution and frame rate, lower the bitrate within a safe range. Keep date, GPS and rotation. Keep the original until the user approves the result (a preview with the size saved). Skip videos that are already small. Later: auto mode, compress new videos at night while charging (opt-in), AV1 where a hardware encoder exists.
6. **Free text search** ("beach at sunset") with an on-device CLIP-style model (SigLIP2's text side; English and Russian).
7. **Media file matrix** (planned 2026-11-13, not started): one tiny made-up file for every kind of photo and video a phone library can hold, each run through the app's real code on the emulator, so a format bug shows up without the phone. Kinds, checks and tools: `docs/media-matrix.md`.
8. **R8 on release builds:** `isMinifyEnabled = true` in `buildTypes.release` (`app/build.gradle.kts`, beside the signing config). Release ships 24.6 MB of unshrunk dex, and Compose expects R8 (smaller APK, faster start). LiteRT calls Java from native code, so add keep rules and check an index run (CPU, GPU and NPU) on the phone. Keep each release's mapping file to read crash traces.
9. **Sound the phone cannot decode** (AC-3, E-AC-3, DTS, in some `.mkv` and camcorder files) plays silent with no word today. Tell the user; design first.
10. **Load time in `make perf`:** ms from opening a screen until its data shows (People, Person, Details, the viewer's sharp photo), like the cold start's timeline time. Library is done (2026-11-05).
11. **Strings in `res/values/strings.xml`,** with `pluralStringResource` for counts. All UI text is in Kotlin now and plurals are English only, so the app can't be translated. Cheaper before more screens are built.
12. **Regenerate the baseline profile** on the emulator (the file is from 2026-10-23 and the code changed a lot), then check cold start with `make perf`. Cold start is ~30 ms up since 2026-11-04, cause unknown (`bugs.md`).
13. **Place name in the day header** (mockup "Photos": `Sun, 28 Sep` + the town, muted). Offline geocoding is done (`photo.town`), so this only reads it into the header. Photos only; videos have a town since 2026-11-07, so they could come later.
14. **Sheets, menus and dialogs: smooth in and out.** The `Menu` part (`Ui.kt`) has no motion yet.
15. **Search: two people at once, and a results grid** instead of one list of hits.
16. **Check the session updater on the phone:** it ships in 0.12.0, so only an update from 0.12.0 or later tests it. Install shows no chooser and no screen, the app closes and updates, data kept. Built 2026-11-23, see `decisions.md`. With it: a Settings open an hour after installing finds a release newer than the installed one.
17. **Play Protect warning:** the app is not registered with Google's developer verification, so installs and updates warn. No permission of ours is on Play Protect's list, so code can't fix it. From 2027 (global), an unregistered app can't be installed or updated on certified phones without Android's "advanced flow" or adb, so the in-app updater stops working. Fixes: full Android Developer Console account ($25, government ID and proof of address), then register `app.memoria` with the release key's SHA-256 (50+ installs: an `assets/adi-registration.properties` snippet in a release). Free limited account: 20 named devices only. A false "Harmful app blocked" can be appealed (support.google.com/googleplay/android-developer/contact/protectappeals). README warns about it (2026-11-26); registering stays the user's call before 2027.
18. **A file that breaks on a real phone gets a made-up copy of the same kind in the test files first,** then the fix. The real file is personal, so it never goes in the repo.
19. **Place covers: small towns can still pick a portrait or a dull shot.** A selfie / group demotion is the next step if it bothers.
20. **Drag and drop: a manual order.** Long-press and drag a photo to a new spot inside an album, so a manual sort works next to the date sort. Later the same drag could order the albums themselves. The order is saved on the phone (folders are MediaStore buckets, so it needs its own table). Design first: the drag, the drop target, auto-scroll at the edge. Open: does it work in Library too (see Open questions).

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
- Manual sort: where the drag lives. On the Photos tab a long-press drag already selects a run of photos (`selectDrag`), so sorting needs its own way in (a Sort pill that turns the grid into sort mode?). And does the Library tab take the drag too, and what does a drag there reorder: the album cards or their photos?
- Districts of very big cities: GeoNames lists some as their own towns (district seats), so a few photos get a district tile instead of the city's. Maybe a big city takes every place within a radius that grows with its population.
