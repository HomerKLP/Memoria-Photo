# Performance

Speed checks on the release build, newest first. Frame times come from a Perfetto system trace.

Record a trace with the `android-profiler` skill. Use a 128 MB buffer: 64 MB filled in 17 s.

```
record_android_trace -t 30s -b 128mb -a io.github.homerklp.memoria sched freq gfx view input am wm
```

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
