# Performance

Speed checks on the release build, newest first. Frame times come from a Perfetto system trace.

Record a trace with the `android-profiler` skill. Use a 128 MB buffer: 64 MB filled in 17 s.

```
record_android_trace -t 30s -b 128mb -a app.memoria sched freq gfx view input am wm
```

## How to measure

Measure only the release build: debug Compose is several times slower, and a fresh install runs uncompiled (every frame
about 2x slower). `make release` installs and compiles it and keeps the app's data.

1. Run `make release`.
2. Pause any index run.
3. Run `make perf`. It uses only taps and `dumpsys`, so the data stays. `bench/perf.py` lists what it measures and its
   options. For one screen, run `make perf S=viewer` (or photos, zoom, library, people, places, favorites, settings).
4. Add the numbers here; if they show a problem, add it to `bugs.md`.

Each number is the median of 3 runs on a real library, so an emulator says little. There is no pass or fail. Frame times
are not load times: a screen with 0% janky frames can still feel slow (blank tiles, a blurry viewer), so watch it too.
About 150 ms is the lowest time the screen capture method can read.

### Baseline profile

Once per release, before `make apk`: run `make emulator`, then `make profile`. It runs on the emulator only, because it
uninstalls the app, and updates `app/src/main/baseline-prof.txt`.

## 2026-12-27: Photos start, the month cover and the list (0.24.0 + `b2cda5b`)

Release build, 8 cold starts in one Perfetto trace. Times are medians; "ready" counts from the process start.

- First frame 131 ms (`am start`). The grid is drawn at ~170 ms.
- Month cover: the scores are ready before the grid in 6 of 8 starts, 3 and 6 ms after it in the other two: grey for a frame at most.
- `groupClusters` on the main thread: 2.9 ms (max 3.3). Not a problem.
- The list, in the background: `motionQuery` 22 ms, then `mediaQuery` 28 ms, then `dayGroups` 6 ms. Both queries at once would save 22 ms at most; not done.
- The whole list is read a second time ~50 ms after the grid shows, in the background, on every start. The caller is not traced.

## 2026-12-27: Places and a town's page (0.24.0)

Smooth: one late frame per open, none that show in a scroll. Release build, dark theme, `make perf S=places` (new screen in
`bench/perf.py`), median of 3 runs. The town rows are one cold start with 4 opens, for a town of ~390 photos with a scene:
the first open, then the median of the 3 more.

| Step | Janky | p90 | p99 |
|---|---|---|---|
| Places, first open | 1.85% (1 frame of 54) | 9 ms | 17 ms |
| Places, first scroll | 0.46% | 6 ms | 9 ms |
| Places, scroll | 0.46% | 6 ms | 9 ms |
| Places, second open | 1.85% (1 of 54) | 7 ms | 16 ms |
| Town page, open, first / later | 3.03 / 3.03% (1 of 33) | 8 / 8 ms | 15 / 14 ms |
| Town page, scroll, first / later | 0 / 0% | 7 / 7 ms | 9 / 9 ms |

- Scenes: 7 built per cold start (open + scroll), 29 ms in total, the slowest 7 ms. They are kept after that.
- Trace of one first open: the late frame is 22 ms on the main thread (31 ms to the screen), ~10 ms of it 4 scene builds.
- "Latest place" (`latestVisit`) runs in the first open too. No frame there stands out but the one above.
- Not measured: a drop after a drag, since it saves a new order.

## 2026-12-25: every screen, before and after the architecture move (0.23.1)

No slowdown. "Before" is the release build of 2026-12-22, "after" the one of 2026-12-25 (`374773b`, new baseline
profile). Dark theme, Immersive layout, `make perf S=<screen>`, median of 3 runs, each from its own cold start.

| Screen | Janky, before / after | p90 | p99 |
|---|---|---|---|
| Photos, first scroll | 0.67 / 0.68% | 8 / 7 ms | 15 / 14 ms |
| Photos, scroll | 0.24 / 0.24% | 7 / 7 ms | 10 / 10 ms |
| Days > Months, after cold start | 1.85 / 1.82% | 9 / 9 ms | 38 / 28 ms |
| Months > Years | 1.82 / 1.82% | 9 / 8 ms | 26 / 28 ms |
| Years > Months | 1.85 / 1.82% | 8 / 9 ms | 24 / 25 ms |
| Months, scroll | 0 / 0% | 9 / 9 ms | 9 / 10 ms |
| Months > Days | 1.79 / 1.79% | 8 / 9 ms | 17 / 18 ms |
| Days > Years | 1.85 / 1.82% | 7 / 9 ms | 23 / 26 ms |
| Years > Days | 1.79 / 1.82% | 8 / 9 ms | 21 / 17 ms |
| Library, open + scroll | 1.1 / 1.1% | 9 / 9 ms | 15 / 14 ms |
| People, open + scroll | 0.51 / 0.51% | 6 / 6 ms | 9 / 15 ms |
| Favorites, open + scroll | 0.32 / 0.32% | 7 / 6 ms | 9 / 8 ms |
| Settings, open + scroll | 0.56 / 1.12% | 6 / 7 ms | 16 / 13 ms |
| Viewer, open + 3 swipes | 1.2 / 0.78% | 10 / 11 ms | 15 / 13 ms |
| Details, open | 0.89 / 0.88% | 8 / 6 ms | 9 / 9 ms |

- Cold start, before: first frame 149 ms, timeline 225 ms. After: 154 and 237 ms (12 starts; the first 3 read 174 and
  239 ms).
- The first zoom pick, after, is the median of 5 more runs: the first 3 read a p90 of 18 ms, the 5 more 9 ms.
- Library: covers shown 148 ms before, 157 ms after the tap (~150 is the lowest the method can read); load 148 and 147 ms.
- No blank tiles on a cold fling, before or after.
- Each zoom pick still has 1 late frame of ~55, as on 2026-12-13.

## 2026-12-16: People & pets open after cold start (0.21.0)

Release build (not debuggable, profile compiled), 3 cold starts, median. `uv run bench/perf.py --people` (new flag) does only this: cold start, tap Library, then tap the People & pets head; ms from the tap to the first screencap that matches the loaded screen (the caps start at the tap).

- Cold start: first frame 155 ms, timeline 221 ms.
- People & pets, open: 315 ms. The screen slides in for 250 ms (`MotionSpec.move`) and a screencap takes ~150 ms, so the data from the preload is there with the slide. The same cap method reads ~150 ms as the lowest ("already drawn").

## 2026-12-16: auto-index check at app start (0.20.0)

The open now checks for new photos at once on the IO thread, not 3 s later. Release build, 5 cold starts with no new photos, median. Only start-up was measured: first frame, timeline, the frames since launch with one fling, and the app's Library load.

- Cold start: first frame 153 ms, timeline 238 ms. Earlier builds read 140-184 / 189-230 ms; no A/B on one build (a release build needs the key).
- Frames since launch, with the first fling: 0.6% janky, p90 8 ms, p99 12 ms. No stutter.
- Library load at start: 160 ms total.
- `make perf` breaks on two script issues: the view menu stays open after a pick (fixed in `bench/perf.py`), and the blank-tile check knows only the light page colour (dark mode stops it).

## 2026-12-13: view menu zoom picks (0.19.0)

`uv run bench/perf.py --zoom --trace`, median of 3 runs on the test phone. Trace of run 1 has `periods`, `zoomTo` and `coverVectors` slices.

- Each pick to Months or Years: ~55 frames, 1 late (1.8%), p99 17 to 36 ms. The first pick after a cold start has p99 36 ms; the warm ones 17 to 27 ms.
- Scrolling is clean: Months 0% janky, Photos 0.2 to 0.4%.
- Cold start: first frame 145 ms, timeline 230 ms.
- The late frames line up with `periods` on the main thread, 3 times per pick: 6 to 10 ms in `zoomTo`, 6 to 8 ms in the new level's `remember`, 6 to 13 ms when the cover vectors arrive (twice, while the old and new level crossfade).
- `coverVectors` takes 22 to 32 ms on the IO thread. Not a problem.
- Screen recordings of a cold start and one Months pick (120 fps, and the user's): the frames are fine (two hitches, 17 ms at 80 ms after the tap, 25 ms at 450 ms), but the covers change 3 times in ~100 ms: near-twin photos, a blank tile, the final photos. Frame times miss this. The cause was that the vectors loaded at the first zoom. They load with the timeline now: a recording on the debug build shows the final covers from the first frame, no blank tile.
- Loading the cover vectors at start-up first ran on the main thread: `tagScores` 9 ms and `coverPoolIds` 20 ms, 4 late frames around 0.5 to 0.8 s after launch. On `Dispatchers.Default` it is 14, 21 and 20 ms (`coverVectors`) off the main thread, with only the app's first 2 frames late. Cold start 138 ms to first frame, 182 ms to the timeline; Photos first scroll 0.44% janky.
- The pick now runs `periods` twice on the main thread (12 and 11 ms), one late frame.
- Open, only if it shows: take month keys without covers in `zoomTo`, cache `periods` per level, pick covers off the main thread.

## 2026-12-12: Photos pinch zoom (0.19.0)

Trace: 17 s on the test phone, pinching between days, months and years by hand.

- 1196 frames, 18 missed the deadline (1.5%). The worst frame took 38 ms.
- 196 frames took over 8.3 ms, 19 over 16.7 ms, 3 over 33 ms.
- In the late frames the main thread ran on the CPU for 377 of 417 ms. No I/O wait, no lock wait.
- Cost inside late frames: recompose up to 12 ms, draw up to 11 ms, layout up to 8 ms.
- RenderThread is fine: under 5 ms per frame.
- Open: which composable recomposes. The release trace has no composable names.
