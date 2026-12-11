# Performance

Speed checks on the release build, newest first. Frame times come from a Perfetto system trace.

Record a trace with the `android-profiler` skill. Use a 128 MB buffer: 64 MB filled in 17 s.

```
record_android_trace -t 30s -b 128mb -a app.memoria sched freq gfx view input am wm
```

## 2026-12-12: Photos pinch zoom (0.18.0)

Trace: 17 s on the test phone, pinching between days, months and years by hand.

- 1196 frames, 18 missed the deadline (1.5%). The worst frame took 38 ms.
- 196 frames took over 8.3 ms, 19 over 16.7 ms, 3 over 33 ms.
- In the late frames the main thread ran on the CPU for 377 of 417 ms. No I/O wait, no lock wait.
- Cost inside late frames: recompose up to 12 ms, draw up to 11 ms, layout up to 8 ms.
- RenderThread is fine: under 5 ms per frame.
- Open: which composable recomposes. The release trace has no composable names.
