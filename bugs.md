# Bugs

Style: one-line description, steps to reproduce, fix ideas. Code paths only when they help. Open bugs in full; a fixed bug becomes one line under Fixed at the bottom (the full write-up stays in git history).

## Adaptive scan can stand still on a phone that calls itself hot early
- Seen 2026-12-26 on an Exynos 2200 phone (debug build, on USB): "Cooling · 0 of N" right after the models loaded, 0 photos in over a minute. Skin 38.2 °C, battery 37.2 °C, status moderate, headroom 0.94.
- Why: this phone's lines are 0.87 (light) and 0.93 (moderate), and a hot run waits until it is below the light line, about 36 °C skin by our estimate. A charging phone in use may stay above that.
- The scan is also slow in Fast (~1.2 s a photo, 3.6 faces each), and that is the models on this GPU, not the CPU or decoding. All 6 run on the GPU. 20 runs back to back, median, on a hot phone (39-41 °C battery), against the test phone's GPU (`decisions.md`, 2026-12-15 and `docs/objects.md`):
  - recognizer 158 ms + quality 6 a face (test phone: 34 for both), tagger 212 (18), YOLO26-M 162 (32), face detector 84 (25), DINOv2 84 (15).
  - Decode ~28 ms a photo on the test set, and the index loop waits 0 ms for it. Copying data in takes ~1 ms.
  - The tagger is the odd one: ~12x slower, the others 3-6x. Cause not known.
- Fix idea: when hot, go on slowly (a longer pause between photos) and stop only at severe or a 42 °C battery.

## Settings says "Done · 0 photos" before any scan ran
- Steps: fresh install, open Settings while the models download. The Scan row reads "Done · 0 photos".
- Why: `FaceSearchRow` shows Done whenever no run is going. Fix idea: a "Not started" text for 0 photos indexed (design first).

## A photo edited in another app keeps its old faces and boxes
- Why: the index knows a photo only by its MediaStore id. An editor that overwrites the file keeps the id, so no run sees the change. The grid tile does update (`modified` in `Timeline.kt`).
- Steps: crop a photo with faces in another gallery app with Save (not Save as copy), open Memoria. Its faces, boxes, tags and cluster stay those of the old picture.
- Fix idea: save `DATE_MODIFIED` on the photo row (new DB version). The plan treats a changed one like gone plus new, so the run drops its rows and indexes it again. Rows from before the migration fill in the value without a re-index. Answers and merges on that photo's old faces are lost, as on any re-index.

## Categories shows a blank page with no categories

Seen on an emulator with no tagger model: the bar says "0 categories" and the page is empty, where Places shows its "No places yet" state. Fix idea: an empty state like Places (design first).

## `BehaviorTest` `person_filterVideos_narrowsTheGridOnly` fails now and then on a busy Mac
- Why: the test does not wait for the photos, which load on IO. Fix idea: `waitUntil` for `tile-1`, as the test at the end of the file does.

## `NavigationTest` `category_fromLibrary_backGoesUpOneScreenAtATime` fails now and then

Once on 2026-12-27, after `LibraryDataTest` in the same run: the Categories page opened without the test's own "Pets". Alone it passed twice. Likely an old library snapshot; not looked into.

## HDR video lights up slower and looks dimmer than in the phone's player
- Seen 2026-11-15, same HLG clip: both reach the same panel peak (654 nits, SurfaceFlinger `displayBrightnessNits`), but the phone's player gets there in ~0.5 s, ours in ~4.5 s, and the user sees the phone's player brighter.
- Why: its video goes to the screen as its own HLG layer (`SurfaceView`), so the phone's HDR / Dolby Vision path maps it. Ours is drawn by the app into its window (8-bit, at most 5x), and the phone ramps that kind of HDR slowly.
- Fix idea: the SurfaceView swap (HDR step 2 in `decisions.md`), which also fixes the judder below.

## Video judders a little when the screen runs at 120 Hz
- Seen 2026-11-15 on the test phone: after a touch (and during a 2x hold) the screen runs at 120 Hz, and a 30 fps clip shows frames 24/33/41 ms apart instead of 33 (2x: 8/16/24 instead of 16). At 60 Hz it is even.
- Why: a `TextureView` shows a frame as soon as ExoPlayer hands it over (up to 50 ms early, on its 10 ms work loop) and ignores the frame's time; a `SurfaceView` waits for it.
- Fix ideas: the SurfaceView swap (HDR step 2 in `decisions.md`); or Media3's `setEarlySchedulingThresholdUs` with dynamic scheduling (experimental).
- Check: `adb shell dumpsys gfxinfo app.memoria.debug framestats` while a clip plays, gaps between IntendedVsync.

## 2x hold takes about half a second to reach full speed
- Seen 2026-11-17, the price of the pause/play fix below: `speed 2x at 23329 ms` → `speed 1x at 25842 ms`, so 2513 ms of picture in 1594 ms of finger (1.6x): about 0.7 s of the hold ran at 1x. On the 11 s clip: 1564 ms in 1111 ms.
- Why: without `setEnableAudioTrackPlaybackParams` ExoPlayer drains the buffered sound through Sonic before the new speed applies. The flag skipped the drain but froze the clock after a pause (Fixed, 2026-11-17).
- Fix idea: wait for the SurfaceView swap (HDR step 2) and see if the drain still matters; or set the speed on the AudioTrack only while a finger is down, if media3 ever offers it per speed.
- Tried 2026-11-17: `1.12.0-beta01` (the newest, one step past the stable 1.11.1) still freezes with `setEnableAudioTrackPlaybackParams(true)` (+63, +29, +27 ms per 0.5 s of play after the second pause). So a media3 bump is not the way; the comment in `Viewer.kt` says so.

## Immersive: a month opener swaps its photo just after a cold start
- Seen 2026-12-17 on the debug build: the opener shows the first cover, then the real one ~0.5 s later.
- Steps: Immersive layout on, close the app, open it. Watch the top month's opener.
- Why: `pickCovers` runs before the tag scores load, then again with them.
- Fix ideas (later, not this release): save the latest month's pick (or the scores) locally and refresh it after every index run, so the opener has the real cover on the first frame; or wait for the scores and show a blank opener until then.

## Each zoom pick in Photos drops one frame
- Seen 2026-12-25 on the release build (`make perf S=zoom`): 1 late frame of ~55 per pick, p99 17 to 38 ms, the worst just after a cold start. Scrolling is clean.
- Steps: Photos > view menu, pick Months, Years or Days.
- Why (trace of 2026-12-13): `periods` runs on the main thread during the pick, ~12 ms each time.
- Fix ideas: take the month keys without covers in `zoomTo`, cache `periods` per level, pick covers off the main thread.

## Sideways, the video More menu runs off the bottom

The sideways screen is 360 dp tall on the test phone. The menu starts at 56 dp and holds 7 items with 2 dividers (410 dp), so the disabled Compress video is cut off. Before Edit in… (2026-12-21) it was 362 dp, already 2 dp over.

- Steps: open a video, turn the phone, tap More.
- Fix ideas: let `Menu` (`Ui.kt`) scroll when it does not fit, or drop Compress video until it is built.

## Move to album sheet ignores the first Back after a sideways swipe

- Steps: viewer > More > Move to album, tap an album, Cancel, swipe left on the sheet, press Back. Nothing happens; a second Back closes it.
- Seen 2026-12-23 on the test phone (debug build). The sheet's code did not change that day; an older build was not checked.

# Known issues and bad patterns

Found while reading the code, not seen on the phone yet. No steps, just the risk.

- **Stopped index leaves new faces out.** `IndexWorker` skips the last `savePeople()` when stopped, so faces added since the last regroup keep `personId = null` and are hidden in People until the next run.
- **Fixing a person's main face moves faces answered against it.** Answers point at the person's main face. If the user moves or removes that main face, after a regroup the faces with a yes for that person follow it. Fix: answer against a few starting faces, or move the answers to the new main face.
- **Some shared state has no owner.** 13 top-level `var`s, 11 for the UI: what the viewer shows and how it lands (`viewTiles`, `viewerTile`, `landing`), the Photos zoom, and the vault's keys. The rest moved to ViewModels and repositories (2026-12-25).
- **`averageLinkage` holds an n×n float matrix in memory** (`Groups.kt`). Since 2026-11-17 a save links people plus loose faces (39 + 471 on the DB copy, ~1 MB), but a full regroup (a `GROUPING_VERSION` bump) still links every starting face: 17 MB at 2052 faces, ~400 MB at 10k. Store half of it (or float16) before libraries get that big.
- **Flaky `NavigationTest.search_categoryWordHit_backReturnsToSearchWithTheText`.** Failed once on the emulator (2026-10-31) with Compose's "Detected multithreaded access to SnapshotStateObserver", no app frames in the trace; the class passed 13/13 on a rerun. If it shows again, look for a draw started off the main thread. 2026-12-23: failed once with a 5 s wait timeout at line 269 (the search hit), passed on a rerun.
- **Emulator: every MediaStore call fails with `unstableCount < 0` after `MigrationTest`.** Android's own provider count breaks for that process, so all later classes fail (2026-12-22, 2026-12-25). Rerun them in a new process.
- **Flaky `LibraryDataTest.rename_isOnSearchFirstFrame`.** Failed once in a class run (2026-12-25): after Back, Search's rows were not in the tree yet, and were there by the time the error was written. Passed 11/11 alone. Likely the check runs before Navigation 3 draws the screen again.
- **Large reads outside a transaction can crash.** A result over Android's 2 MB window is read in parts; if rows leave it in between, the next part is gone (the tag scoring crash, Fixed). Same shape: `personFaceVecs()` (Help recognize, Merge with) and `personFaceVecs(id)`, ~950 faces per window; `placed()` and `photosIn()` only past ~10k photos. Writers: an index run, a face marked not a face, locking. Not seen. Fix: read ids first, then the rows in parts that fit one window (`vectorsOf` does). Not `@Transaction`: such a read waits for any open transaction (measured 2.5 s against 1 ms), so these screens would wait for a regroup. `faceVecs()` is safe: regroup reads it inside a transaction.
- **Dead `photo.path` column.** `PhotoRow.path` (`Index.kt`) is written on insert but no query reads it. Remove it when the schema is next touched (needs a migration).
- **Settings asks for the update status on the main thread.** `SettingsViewModel` calls `Updates.status()` on main when it is made and in `load` (both through `readUpdate`). It always reads prefs and `getPackageInfo`; when a newer version is stored and a download `id` exists (download in flight), it also runs `DownloadManager.query()` (binder IPC, cursor read) and maybe `remove()`. First frame may hitch a little on a busy phone. `checkUpdate`, `downloadUpdate` and `cancelUpdate` call it there too, and `Updates.cancel` does `remove()` on main. Fix ideas: keep the last `Updates.State` seeded so the first frame is right, gate the stale check until the load arrives or it fires `checkNow()` on every open, and move all `status()`/`cancel()` callers to IO (or make `status` suspend). Not seen on the phone, not measured.
- **An index run can wipe all people and names with partial access.** `indexPlan` treats every photo MediaStore does not list as deleted. With Android 14+ "Select photos" the app, while open, sees it as full access; a null media query or an SD card out (ignored, the user's call) does the same. Not reproduced. Fix ideas: declare `READ_MEDIA_VISUAL_USER_SELECTED` so it reads as no access (changes what the Photos tab shows, so not done), and fail the run on a null query.
- **Batch actions over 2000 items crash.** With `targetSdk` 36 Android throws `IllegalArgumentException` for a trash, delete, write or favorite request over 2000 uris. No caller splits the list: Empty trash and Select all + Delete are the likely ones. Fix: ask in parts of 2000.
- **The tile cache trim can crash.** `trimThumbs` (`Thumbs.kt:264`) sorts by the live `lastModified`, while `readThumb` changes it on other threads. The same sort on the JVM (30,000 files, 4 threads) threw "Comparison method violates its general contract" 20 times of 20. Only past the 1 GB cache limit. Fix: read each date once, then sort.
- **Screen functions hold too much.** `Viewer` (~610 lines), `App` (~350) and `PhotosContent` (~350) mix state, gestures, file work and layout. `PhotosContent` also filters the whole list again on every recompose, so each tile picked costs more in a big library (not measured).
- **The viewer does file work on the main thread.** Favorite and Move (`changeFavorite` and `move` in `ViewerViewModel`), Show in album (`onShowInAlbum` in `MainActivity.kt`), `withClips` before the Android dialogs and the locked folder's `VaultStore.item` all read or write there. The select mode already does Favorite on IO. `Models.status` also runs there on the first frame of Library and Settings. Not measured. Fix: `Dispatchers.IO`, and StrictMode in debug builds to find the rest.
- **The MediaStore row to `Tile` code exists 5 times.** `timeline`, `trash`, `photosByIds`, `albums` and `moveTargets` already differ: `trash` has no `fallbackDate`, so a file with no date gets date 0, and only `timeline` sets `real`. Fix: one mapper and one column list.
- **Android's confirm flow is copied in 6 files.** `MainActivity`, `NewAlbum`, `Selection`, `Trash`, `VaultScreen` and `Viewer` (3 times) each keep their own launcher and pending state. The 2000-uri fix needs one shared place.
- **Ids and boxes have no types.** Photo, face, person and album ids are all `Long`, so a mix-up compiles. A locked photo is a negative id. Boxes are bare `FloatArray`s: fractions of the photo, decoded pixels or video pixels. Fix: a `value class` per id and a box type that names its unit, when that code is next touched.
- **The month grid with select mode is copied in 5 screens.** `AlbumContent`, `VideosContent`, `FavoritesContent`, `PersonDetail` and `PlaceContent` each build the same top bar swap, month slider, tiles and Select bar; `ClusterContent` has it without months. A change to selecting needs 5 or 6 edits. Fix: one shared grid part in `Ui.kt`, the screens pass their months and extras.
- **Five sheets draw their own Cancel / Save row.** `MergeContent`, `ChangeCoverContent`, `NamePersonContent`, `NewAlbumContent` and the name step in `Move.kt` copy it, while `UnmergeContent` uses the shared `ActionBar`. Fix: `ActionBar` in all of them, after a look at the mockup.
- **Smaller copies.** The people list and its sort are written in `peopleDataOf` and again in `DetailsPanel`, which lacks the user's own order (`pos`), so Who is this? in the viewer lists people in another order than People. `AutoIndex`, `Clusters` and `IndexWorker` open the `index` prefs themselves, past `IndexProgress`. Dev tools and the media check sit in `src/main` behind a runtime flag, so release builds carry them.

# Fixed
- 2026-12-23 The app crashed on first open after a `tags.json` change (more than ~670 photos): the Photos covers and the Library preload scored at once, and one's query shrank under its read (`startPos N > actual rows 0`). Both now read the ids, then 500 vectors a query (`scoreNew`), so no result is read in parts. A first fix in one transaction (`0f0c84d`) made them wait for any open one, like a regroup. Reproduced only on the emulator, which logs it without crashing.
- 2026-12-13 People: covers looked soft at 96 dp. Pictures cut before 0.14.0 had a 288 px long side (~224 px short, stretched 1.3x); the recut in 0.14.0/0.15.0 fixed 2185 faces. In the debug DB 35 of 47 covers now match 96 dp at 3x. The rest: 8 pets cut from the 640 decode (up to 1.75x, left as is) and 4 faces small in their photo (no more detail).
- 2026-12-13 `make layout` passed with 0 tests run when the emulator died under it (two runs at once) or `T` matched nothing. It counts only the result XMLs newer than the lock dir (its mtime is the run's start), and fails on 0 tests or a `testRunFailed` case (a run that crashed or hit `INSTRUMENTATION_FAILED` still gets BUILD SUCCESSFUL). One run per emulator at a time: `layout` takes `/tmp/memoria-layout-<serial>.lock` (a `mkdir`, released on exit or Ctrl-C) and a second run waits, since the AVD keeps one result XML and two runs would read each other's. Checked: `T=NoSuchTestXyz` fails, a one-test run passes, a held lock waits.
- 2026-12-13 Cold start read ~30 ms slower than on 2026-11-04 (184 / 230 ms on 11-26). Not seen again: the release build of 12-13 reads 140 / 189 ms (`make perf --zoom`, median of 3), faster than 11-04 (151 / 201). Not checked on a build with `0a2ae76`.
- 2026-12-13 A pinch on the part of Photos still in view, while the tab pager slid to Library, zoomed the grid behind the page. The pinch is off when the pager's target at touch is not Photos (`canPinch`); `photos_pinch_duringSwipeToLibrary_doesNotZoomTheGrid`, checked on the phone.
- 2026-12-12 Photos view menu stayed open under Library after a swipe, and Back closed it unseen. A tab swipe now closes it (`away` from the tab pager); `swipe_withTheViewMenuOpen_closesIt`.
- 2026-12-11 `NavigationTest#swipe_movesBetweenTabs` failed 3 times (CI 2026-12-03, emulator 2026-12-06 and 12-09): "Search is not displayed" after the swipe back to Photos. The swipe dragged at the screen's center, and once `library load` finished the Albums row sat there; a row keeps horizontal drags, so the tab never flipped. The swipe runs along the top bar now (144 px), and `swipe_afterTheLibraryLoads_movesBetweenTabs` pins the loaded case.
- 2026-12-09 Grid tiles were the camera's EXIF preview: soft, mirrored, sometimes another frame, so the viewer jumped on open. Each tile is made from the file and saved in the cache folder (`ThumbCacheTest`, `ThumbDiskTest`, `PhotoFileTest`); built, release check open (above).
- 2026-11-19 Viewer sideways: a pull down showed the grid laid out sideways until the phone turned back. The picture leaves on black now, then the window turns upright and the grid fades in (`turning`, `reveal`, `OrientationTest`).
- 2026-11-19 Viewer sideways, details: a pull with the list scrolled moved the sheet and closed it at once. The list scrolls back first, sideways too; the sheet follows only at the top of the list.
- 2026-11-19 Viewer sideways: the phone's status bar showed over the photo and the player. It stays hidden sideways, and the bars take the status and nav bar height there, so the controls get the room.
- 2026-11-18 Regroup rewrote every face row on each save (clear every `personId` and `nearSure`, then write every person's faces): ~350-450 ms of a save with nothing new. It writes only the faces whose person or flag changed (`faceWrites`, `RegroupTest`), and `nearSure` is part of the diff since the full clear was its only reset. On the phone (debug, 2026-11-18): three saves with nothing new 518, 539 and 313 ms (grouping 374, 395, 201), so the rest fell from ~350-450 ms to 112-144; 47 of 47 people kept their ids, and the pulled DB had no face linked to a missing person and every main face with its person.
- 2026-11-15 Viewer: opened from a screen over the Photos tab (Search > Videos), a close after a swipe flew to a thin strip at the left edge or faded. Both grids wrote the same id in the global `tileSpots`, and the hidden tab's tile could win or delete the visible one. The tab's tiles now write only while the tab is on top, and a tile removes only its own entry.
- 2026-11-15 Player: a 2x hold started about 1 s late and froze the picture 4 times (60-75 ms): ExoPlayer changed the sound's speed only after its 0.5 s of buffered sound played out. The system now changes the speed (`setEnableAudioTrackPlaybackParams`), so 2x starts at once.
- 2026-11-15 Player: HDR clips (HLG, PQ, Dolby Vision) looked dull: a `TextureView` shows HDR only in an HDR window. The viewer sets `COLOR_MODE_HDR` while the player holds an HDR clip, so two HDR clips in a row never dim in between. The phone fades the brightness by itself (3 to 5 s), so the app does not.
- 2026-11-15 iPhone HEIC selfies showed upside down in the viewer and sideways in the grid: `ImageDecoder` applies `irot` and drops `imir`. Every decode (grid, viewer, index) reads both boxes, hides them and turns once (`plainSource`); faces found before the fix keep their row (`matchFaces`).
- 2026-11-13 Search built its own copy of everything on every open (a MediaStore scan, every tagged face, tag scoring twice). It reads Library's snapshot now, and `libraryData` scores the tags once.
- 2026-11-13 Viewer: a tap hid the bars at once, but the status bar stayed for over a second. The app left the system bars on Android's default behavior, which fades them out over 1.5 s; the immersive behavior (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`) slides them out in 340 ms.
- 2026-11-13 Player: a drag on the seek bar moved only the knob; the video jumped on the lift. It seeks as the finger moves now, in Media3's scrubbing mode.
- 2026-11-13 Player: a swipe dragged past the middle and back left the video as a still with its sound running (the `ready` flag stayed off). The video now shows on the page whose file the player holds (`prepared`), and moves with it.
- 2026-11-13 Player: every video page got the playing video's shape, so a portrait clip next to a landscape one slid in small, then jumped. A neighbour keeps its own poster's shape.
- 2026-11-13 Player: closing a video, the picture swapped to another frame at the start and again on landing (the tile shows MediaStore's middle frame). The live frame shrinks now (paused), and the tile's picture fades in over the second half of the way.
- 2026-11-13 Player: the poster was "any" frame (`-1`), not the first, so the picture changed when playback started. It is frame 0 now.
- 2026-11-13 Player: the controls never faded while playing; the mockup says 2 s after the last touch. They fade now, and stay while paused, with More or the details open.
- 2026-11-13 Player: unplugging headphones kept the sound going on the speaker. `setHandleAudioBecomingNoisy`.
- 2026-11-13 Player: the start of every swipe on a video counted as a 2x hold for one frame (pill flash, speed blip): a cancelled wait looked like a timeout.
- 2026-11-13 Player: the clock read the player 4 times a second: the knob jumped back after a seek, and short clips moved in big steps. It reads every ~3 px of the line now, and a seek moves the knob at once; the bottom line is drawn from the clock without recomposing the viewer.
- 2026-11-13 Player: the progress line showed while the page moved (open, close, pull). Only with the bars hidden and the page still now.
- 2026-11-13 Player: mid-swipe the bar showed the last clip's time and length. The clock follows the player only while it holds the page's video.
- 2026-11-13 Player: the "cannot play" card dimmed the top bar, missed "MP4 · 48 MB" and used Material's button. The bars sit over the scrim, the facts line is there, the button is `PillButton`.
- 2026-11-13 Player: the seek line was 1.5 dp (mockup: 4) and the knob had no shadow.
- 2026-11-12 Player: the video stayed full screen over the grid while the viewer opened or closed, and over the details panel. The fix assumed a `TextureView` ignores the page's motion; it does not (Compose draws it inside its own layers), and the 2026-11-13 review put the video back on the moving page (`videoPage_pictureMovesWithThePage`).
- 2026-11-12 Player: the lift that ends a 2x hold also counted as a tap, so the bars slid open after every hold.
- 2026-11-12 Player: the page was sized by the tile's MediaStore ratio (0 for some files) until the player reported, so the box jumped as the video started. The poster's own shape is the fallback now.
- 2026-11-12 Player: the screen could sleep under a playing video. `keepScreenOn` while it plays.
- 2026-11-12 Viewer: the bars took their padding from the visible system bars, so hiding them on a tap moved the icons by the status bar height while they faded, and so did the grid under them. The height now comes from the bars even while hidden (`*IgnoringVisibility`).
- 2026-10-15 Viewer: screen-sized photos did not fill the screen. The photo fills it, bars float on top.
- 2026-10-15 Viewer: zoomed photo drawn over the next one. Pager pages don't clip: `clipToBounds`, pan clamped to the fitted photo.
- 2026-10-15 Viewer: panning while zoomed crawled. `pointerInput` must come before `graphicsLayer`, or deltas arrive divided by the zoom.
- 2026-10-16 Favorites: back from the viewer jumped to the top. `SaveableStateProvider("favorites")`.
- 2026-10-16 People: back from the viewer lost the open person. `SaveableStateProvider("people")`.
- 2026-10-16 People: back from a person lost the list scroll. Grid state lifted above the list/person branch.
- 2026-10-16 Library: People row twitched while scrolling. A `LazyRow` is as tall as its visible items; unnamed people keep an empty name line.
- 2026-10-16 Layout jumps on load and on state change (audit). Placeholders hold the space; the rule is in `AGENTS.md`.
- 2026-10-17 Face pictures stuck on the old face. `FaceImage` resets when the face changes.
- 2026-10-17 Person: merged photos showed only after a tab reload. The grid reloads when the photo list changes.
- 2026-10-17 Help recognize card always said "3 faces to check". It counted `take(3)`.
- 2026-10-17 Unsure faces card note wrapped for unnamed people. Shorter text ("8 to check").
- 2026-10-17 A removed sharp face was sure in its new person. A face with any No is sure only after a Yes.
- 2026-10-17 "1 photos", "1 faces to check". Singular forms.
- 2026-10-17 Details said "GMT-" for zones west of GMT. Kotlin's `if` took the rest of the line; `DetailsZoneTest`.
- 2026-10-17 Destructive migrations. Only v1-3 DBs are wiped; a missing migration fails `MigrationTest`.
- 2026-10-17 Month slider knob smaller than the mockup. 24 dp knob, 18 dp dot.
- 2026-10-17 Timeline month header not sticky. `stickyHeader`.
- 2026-10-17 Photos app bar had no search icon.
- 2026-10-18 Grid: blurry tiles on old camera photos (160x112 EXIF preview). `Thumb` decodes the photo itself when the thumbnail is under 200 px.
- 2026-10-18 People: blurry face pictures. Saved at 288 px, old ones cut again once.
- 2026-10-18 Person: back from the viewer landed at the top. `cachedProduceState`: an empty first frame clamps the restored scroll.
- 2026-10-18 Library tab felt laggy. Library, People and Details read faces without vectors (`taggedFaces`), counts use `libraryPhotoCount`.
- 2026-10-18 Empty album stayed open after its last photo left. `CloseWhenEmpty` on Album, Place, Videos and Person.
- 2026-10-18 Old cover flashed on Library after Change cover. `updateCached`.
- 2026-10-18 Crash when a tile left the grid while the viewer opened ("layouts are not part of the same hierarchy"). `motion()` guards `localBoundingBoxOf` and falls back to a fade.
- 2026-10-19 Photos tab-tap scroll to top stuttered. Measuring the distance with `scrollBy(-1e9f)` composed every row (1 s freeze, `gfxinfo` showed ~1% janky); now it jumps to three screens below the top first.
- 2026-10-19 Double-tap zoom always zoomed to the center. `zoomToFocusPan`.
- 2026-10-19 Month slider: taller than the mockup, knob stopped above the rail's end, only on the timeline. Tick marks removed (the user's call).
- 2026-10-20 Grid and viewer felt slow though frame times were fine. Grid loads a screen ahead with no fade and a 128 MB cache (no blank tiles); viewer decodes by halving into a hardware bitmap (tap to sharp ~330 -> ~175 ms).
- 2026-10-20 Viewer opened blurry, then sharpened. The sharp decode is at screen size now, so the fade is short.
- 2026-10-21 Back from an opened screen stuttered (Library). The tab stays composed under the opened screen.
- 2026-10-21 Back from a person showed the People list while sliding out.
- 2026-10-22 Photos tab stuttered on first load. Debug build only; judge smoothness on release.
- 2026-10-22 Flaky `library_pauseResume_progressBarKeepsLength`. The test went with the Library progress bar.
- 2026-10-22 Screenshot baselines depended on the machine's time zone. The preview passes UTC.
- 2026-10-22 Help recognize card text shifted left with fewer than 3 faces. The stack is always 3 faces wide.
- 2026-10-22 Photos tab reloaded the timeline while the app was in the background. One reload on return.
- 2026-10-22 Viewer: system bars stayed visible in the tapped state. Gone after a later viewer change.
- 2026-10-22 Memoria Debug never auto-indexed new photos: the models copied by hand were `shell`-owned and unreadable, so `modelsReady()` stayed false. `make push-models` sets the rights.
- 2026-10-23 Emulator: its software OpenGL GPU gave one face's result for every face after the 51st. `FacePipeline` runs the CPU on the emulator now.
- 2026-10-27 Grid tiles pixelated on some DSLR photos. An exact 480 px decode skipped pixels; now halving only.
- 2026-10-27 Opening a photo: the grow animation skipped or broke. It is a spring from rest now, and the grid stays put. The mature open landed 2026-11-03 (`decisions.md`).
- 2026-11-03 An album named with 5 spaces showed as "(invalid)". Android makes "." and ".." into "(invalid)", and a keyboard likely turned the spaces into a dot. Next and Move stay off for names of only dots (`NewAlbum.kt`, `Move.kt`); not reproduced with the keyboard.
- 2026-10-29 A cat and a fish meme formed a person. A face outside every person box is dropped (`inPerson`, `Index.kt`), shipped in 0.4.0. The fish photo is not checked on that phone.
- 2026-10-30 Pet groups mixed different cats. Noodle pet vectors, boxes 0.7+, cut 0.68, split pets join under 0.76: none mixed; quality is below people's, limited by the models (`docs/objects.md`).
- 2026-10-31 Person or Pet screen kept a face removed in the viewer (Remove tag on a one-picture New pet left "1 photo"). A fix in the viewer now bumps `peopleSaved`, so the screen reloads and closes when its last face left.
- 2026-10-31 Index notification stayed after the run when a tap on it had dropped the foreground. The worker cancels it in `finally`.
- 2026-10-31 Back to Photos from Library jumped to the top after any earlier tab tap: the effect replayed the old tap. Only a newer tap scrolls now, and the bar that scrolled away stays away (`rememberSaveable`).
- 2026-10-31 The Photos grid under an opened screen followed the viewer too, walking up to 50 screens per swipe. Only the tab on top follows (`onTop`).
- 2026-10-31 Merge with re-sorted a moment after it opened. The grid stays empty until the face vectors load.
- 2026-10-31 Help recognize: a Yes on a face under 0.3 quality settled look-alikes only until the next regroup. `twinsOf` skips such faces, like the regroup.
- 2026-10-31 Help recognize: Someone else showed main faces, not covers, out of People order, and a New person could take a pet's name. Its No is one transaction now (`removeTag`).
- 2026-10-31 Move to album read the folder path as the file name for photos with no date taken. It reads `DISPLAY_NAME`.
- 2026-10-31 Month slider landed 1-2 items early after a reload with the same month count. The drag reads the latest month starts.
- 2026-10-31 Viewer froze for a moment on the first photos (debug). Not seen again after the hidden-grid fix.
- 2026-10-31 Release ran uncompiled after an update. Release APKs ship `assets/art-profile/baseline.prof`, which Android 15+ reads at install.
- 2026-11-01 Viewer: a blurry, zoomed copy stayed above and below a photo whose camera preview had another shape (a 3:4 middle cut of a 4:3 photo). `Thumb` decodes the photo itself when the preview's shape differs (`Tile.ratio`).
- 2026-11-02 `Person.photos` was a `get`, so People, Library, Search, Details and Help recognize recounted each person's photo count on every read, inside their sorts too. Counted once when the snapshot is built, like `faces` (`People.kt`).
- 2026-11-02 Only take the NPU on a Qualcomm chip: LiteRT's NPU fails quietly and runs on the CPU elsewhere, so `Net` drops it unless `Build.SOC_MANUFACTURER` is Qualcomm (`Faces.kt`).
- 2026-10-31 Viewer stuttered on a fast swipe to a neighbour. Decodes run two at a time and drop pages swiped past (`viewerLoads`), and only the tab on top follows the viewer. Checked smooth on release 2026-11-03.
- 2026-11-03 Library cover rows showed another item's photo while a scan reordered them. `Thumb` keys its state by `tile.id` (`ThumbTest`).
- 2026-11-03 Opening one Category or Place built every category or town from a full MediaStore scan. They read only their own photos now (`loadCategory`, `photosIn` + `photosByIds`).
- 2026-11-03 The Details panel read every tagged face on each swipe-up. It reads the person names now; the full list loads only when a face is tapped, for Who is this?.
- 2026-11-04 Grid tiles soft for JPEGs with a small camera preview, and mirrored previews (tags 2, 4) shown as stored. `Thumb` decodes the file when MediaStore's picture is under a tile / 1.2 (not HEIC) and asks for a tile-size thumb (`PhotoFileTest`). Release scroll checked 2026-11-04 (`make perf`): 0% janky, 0% blank tiles.
- 2026-11-04 DNG photos with a turn tag showed sideways: Android decodes a DNG as stored. Grid, viewer, index and Help recognize turn by the TIFF tag (`dngTurn`, `turnedBy` in `Faces.kt`). Checked on the phone with a made-up tag 6 DNG.
- 2026-11-06 Library opened slowly on the first open after launch: the load ran inside `LibraryScreen`, so the tab waited for it and showed grey tiles. `libraryData` loads once now and `preloadLibrary` warms it at launch, so the first open starts from data.
- 2026-11-06 Video GPS read as "no GPS" for every video. Android hides the location behind the plain video URI; `MediaStore.setRequireOriginal` in `videoGps()`, as `Details.kt` already does.
- 2026-11-13 Photos lost the open and close animation, the drag-down and the details square: the page only counted as current when the video player held its file, and a photo never sets that flag. `pageIsCurrent` leaves the player out for photos (later dropped: the page in view takes the motion, the player only decides where the video shows). Checked on the phone: the photo grows out of its tile and shrinks back.
- 2026-11-13 A nudged video page restarted its video from 0 when the pager snapped back: the settle step re-prepared the same file. `prepared` remembers the tile the player holds, so the same video is never prepared twice.
- 2026-11-15 People & pets: the first open after launch was empty while its list loaded, then 28 covers came one by one (all shown 0.2-0.37 s after the tap). `preloadPeople` warms the list and the first 60 covers at app start, after `preloadLibrary`; the first open now loads nothing, like the second (3 cold starts on the phone, debug).
- 2026-11-17 Regroup linked every starting face again on each save: an n×n table (2013 faces, 16 MB, 2-3 s on debug) that would run out of memory around 4-8k faces. Saved people now keep their faces and the linkage goes on from them (`groupFaces`, `averageLinkage` with group sums); a new `GROUPING_VERSION` regroups everyone once. On the phone (debug): the one-time full save 2313 ms (grouping 1622), then 613-824 ms (grouping 265-372); all 46 people kept their ids, names and hidden flag, no old face moved. Reading and rewriting every face row (~350-450 ms) is now the bigger part.
- 2026-11-17 Player: two pause/play taps froze the clock (sound gone, picture at ~1/3 speed), and 10 s later the "can't play here" card. `setEnableAudioTrackPlaybackParams` made the AudioTrack stop consuming after a pause while media3 kept it as its clock, until `StuckPlayerDetector` threw `ERROR_CODE_TIMEOUT`. The flag is gone and ExoPlayer changes the sound's speed itself again. On the phone (debug): 5 pause/play cycles on a 1080p and a 4K HEVC clip advance 1 s per second, the 4K clip played to its end with 0 dropped frames and 0 audio underruns; seek, 2x hold, swipe to a photo and back, and close checked too. The 2x hold starts again about 0.5 s late (open bug above).
- 2026-11-18 Library's snapshot loaded twice at once: at start (the warm-up and the tab) and on every Back from Search, Places or Categories (the leaving screen and Library asked together). `sharedValue` now keeps one load per stamp in an app scope (`SharedCacheTest`); emulator: Back went from 2 `library load` lines to 1. Also from the 2026-11-18 review: Places stayed stale after a delete in a town while indexing was paused (select-mode edits now bump the global `viewerEdits`, which is in the stamp); Videos went back to its own `albums()` scan, since an edit there rebuilt the whole snapshot; Help recognize and Merge with read only people's faces (`personFaceVecs`); the Place screen reads only its town's tags (`tagsInTown`).
- 2026-11-22 Trash was sorted by whole days left, so items deleted on the same day tied and kept MediaStore's order. It sorts by `DATE_EXPIRES` now: the newest delete first. Checked on the phone: 28, 27, 27, 27, 25, 25, 24 days top down.
- 2026-11-24 Updates could stay on an old version (the user's report): after installing the found release, the row said "Up to date" until the next daily check (up to a day, longer under Doze), and Update / Retry downloaded the version saved at the last check. Settings now checks silently when the row is up to date and the last check is over an hour old (`Updates.stale`), and `Updates.download` checks again before it enqueues (`UpdatesCheckTest`).
- 2026-11-24 Locking big files looked frozen: Lock encrypted every file before Android's question, with nothing on screen. Now a "Locking" dialog shows after 300 ms with a bar by bytes; Cancel and Back stop it and take the copies back out (`BehaviorDeviceTest#lock_cancelWhileLocking_leavesTheGalleryAsIs`, `#lock_slow_showsBytesThenAndroidAsks`, red first). Move out got the same dialog ("Moving out"). Checked on the phone by the user: Lock and Move out both show the progress.
- 2026-11-25 A model file that would not load started an empty run on each app open: its photos stayed in the catch-up plan. The worker now marks that copy of the file, and auto-start counts no catch-up work for it until it loads again or a new download replaces it (`modelsUsable`, `IndexLogicTest`).
- 2026-11-26 A WhatsApp photo showed 00:00: its name has a date only, and `fallbackDate` filled the time with `000000`. Now the day comes from the name and the time from the file (`PhotosDateTest#dateFromNameWithoutTime`, red first). Checked on the phone: Details shows 23:21, the file time. On the test phone about a third of the files have no `date_taken`; most are Takeout imports whose file time is the import day, so names stay a date source.
- 2026-11-28 People: covers looked soft at 96 dp. `faceThumb` capped the long side at 288 px, but the circle fills by the short side (224 px, stretched 1.29x). Now the short side is 288 px, new faces only (`FaceThumbTest`).
- 2026-11-30 Viewer details stalled on the first swipe up after app start: the panel parsed the 139k-town list to name the place. It reads the saved `photo.town` now; a photo not indexed yet shows no Place.
- 2026-11-30 Albums showed a blank screen for ~125 ms on its first open (debug). Library's start-up load now fills its cache.
- 2026-11-30 Merge with summed every person's vectors on the main thread: ~21 ms of the sheet's slide-up (debug). The sums run on IO now.
- 2026-12-01 Dark theme: after the viewer closed, the status bar icons stayed black on the black app. Its close always set dark icons; now they follow the theme (`ViewerBarsTest`, red first).
- 2026-12-02 Locked folder: tiles looked blurry on a phone whose camera writes a small EXIF preview. Lock saved MediaStore's thumbnail, that preview, as is. It now decodes the photo at tile size, and a small saved one is made again once from the locked photo (`VaultStoreTest`, red first).
- 2026-12-02 Photos and Favorites without access: after two no's Android stopped asking, so "Allow access" did nothing. The shared empty screen now says Open settings then and opens the app's settings page; access is checked again on return.
- 2026-12-13 Photos: the first zoom to Months after a cold start changed the covers 3 times in ~100 ms (near-twin photos, a blank tile, the final photos), because the tagger vectors loaded at that zoom. They load when the timeline does now (checked on the debug build with screen recordings). Left: `periods` runs 3 times on the main thread per pick (6 to 13 ms, one late frame); see `docs/perf.md`.
- 2026-12-13 Photos: a pinch right after a quick swipe from Library sent the tab pager back to Library. The swipe was still settling, so the pager still counted Library as its page. `pagerFingerDown` (`Periods.kt`) now notes the page it heads for when a finger lands (`BehaviorTest`, red first).
- 2026-12-15 A pet merge undid itself at the next regroup. A pet's main picture can be one the user moved to it in the viewer; the grouping leaves answered pictures out, so the merge found nothing. `groupPets` now follows the picture's Yes to the picture it joined (`PeopleLogicTest`). A picture moved later onto such a pet (its Yes points at the moved main picture) was dropped the same way; fixed too. Not on the phone yet.
- 2026-12-15 Clusters: a photo the tagger could not read (an empty vector) crashed the cluster pass when a readable photo of its day came next. The run failed before People were saved and before the stamp, so every app open ran it again. `findClusters` treats an empty vector like none (`ClustersTest`, red first). Not on the phone yet.
- 2026-12-15 Clusters: a photo whose day changed (its date or the phone's time zone) stayed in its old group, and a group's other photos left their own day's grid. `groupClusters` now stacks only the photos in the best photo's day (`ClustersTest`, red first).
- 2026-12-15 Photos: the viewer swiped onto a photo inside a group tile left the grid where it was, and closing had no shrink back. A group tile is now the spot of all its photos (`TileImage`), and `FollowViewer` scrolls to it (`BehaviorTest`, red first).
- 2026-12-15 Photos: a motion photo as a group's tile drew its icon over the count, in the same corner. A group tile shows only the count, as in the mockup (`BehaviorTest`, red first).
- 2026-12-16 Settings: a photo added while Settings was open made the Scan row say "4820 of 4820" during its run. The total loaded once per open; it now reloads when a run starts and ends (`Settings.kt`, checked on the phone, no test: the user's call).
- 2026-12-22 Photos: a near-black pocket shot became the month cover: the `nice` prompt gave it more than every real photo that month. 13 junk lines in `tags.json` now put empty shots, screens, papers and labels last (`docs/tagger.md`, "Cover lines"; `CategoriesTest` with made-up shots, red first). Not checked yet with a new covered-lens shot on the phone.
- 2026-12-22 An index run with no photo access (permission taken away, then a background rerun) deleted the whole index, people and names with it. The run now stops first (`IndexAccessTest`, red first). "Select photos" access is still open (above).
- 2026-12-22 A named or hidden person or pet that fell under 6 photos (one delete was enough) was dropped, name too. They stay now; unnamed ones still need 6 (`enough` in `Groups.kt`, `RegroupTest`, red first). One with no sharp face left still goes. Not checked on the phone.
- 2026-12-22 Move out of the locked folder deleted the encrypted copy before the plain one was on disk, so a power loss could lose the photo. `writeBack` syncs it first (no test for a power loss; `VaultStoreTest` move-out passes on the emulator).
- 2026-12-24 Share from the Locked folder went on after the app was left and could open Android's share sheet over a locked folder. Leaving the app now cancels it (`rememberVaultShare`, `ShareCopiesTest`, red first).
- 2026-12-25 Library: favorites (or deletes, locks, moves) made in the Photos grid did not change its counts until another screen opened and closed. Library now also reloads on `PhotosRepository.edits` (`LibraryDataTest`, red first).
- 2026-12-25 Viewer: a Yes in Android's favorite dialog (a photo another app owns) left the old heart in the grid until the reload. The Yes now changes the grid too (`PhotosViewModelTest`, red first).
- 2026-12-25 Favorites: a load that read before a delete could write after it, so the photo came back for a moment. Favorites now drops such a load, like the timeline (`PhotosViewModelTest`, red first).
- 2026-12-25 Viewer: each photo whose face sheet was opened kept its own people list until the viewer closed. Closing the sheet now drops it (no test).
- 2026-12-26 Folders to skip (and the album's Don't index) did nothing to a scan that was already running, and the Scan row showed more done than the total. A change now restarts the scan (`AlbumsViewModelTest`, red first).
- 2026-12-26 Locked folder: a list read that began before the folder closed could write after it was open again, so "Nothing locked yet" showed for a moment. Such a read is now dropped (`LockedViewModelTest`, red first); `locked_comingBack_waitsForTheList` failed now and then because of it.
- 2026-12-27 Places showed a city's districts as places of their own (Brooklyn next to New York City). A big city now takes the smaller towns around it, up to 30 km, and saved photos move by themselves (`TownsTest`, red first; `DaoTest`).
- 2026-12-27 Who is this?: with many people, New person was under the whole list, off the screen. It is now right under the search field (`BehaviorTest`, red first).
- 2026-12-27 A fast scroll in a sheet closed it, right after it opened or when swiping again at the end of the list. Material 1.4.0 moves its sheet a little past the top both times, and takes "hidden" as the nearest stop from there. The shared `Sheet` (`Ui.kt`) holds the end of a swipe until the sheet is still (`BehaviorTest.whoIsThis_fast*`, red first).
