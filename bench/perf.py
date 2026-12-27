"""Speed numbers from the phone: cold start, janky frames per screen and per zoom pick, memory, blank grid tiles and Library's time to show covers, on the installed release build.

Only taps, swipes and dumpsys, nothing is installed or removed, so the app's data stays. Works in the light and the dark theme.
Install the build first (`make release`). Usage: uv run bench/perf.py [--runs 3] [--serial ID] [--trace] [--zoom] [--people] [--screen NAME]
--trace also records a Perfetto trace of the first run's zoom-pick part into testdata/out/ (it stays local: it names the app's threads and files).
--people only runs the cold start and the People & pets open from cold start (~15 s a run).
--screen runs one screen from its own cold start: photos, zoom, library, people, places, favorites, settings or viewer.
"""
import argparse
import html
import os
import re
import statistics
import subprocess
import sys
import time

PKG = "app.memoria"
TRACE_ON_PHONE = "/data/misc/perfetto-traces/memoria-perf.pftrace"
TRACE_CONFIG = f"""buffers {{ size_kb: 131072 fill_policy: RING_BUFFER }}
duration_ms: 120000
data_sources {{ config {{ name: "linux.ftrace" ftrace_config {{
  ftrace_events: "sched/sched_switch" ftrace_events: "sched/sched_waking" ftrace_events: "power/cpu_frequency"
  atrace_categories: "gfx" atrace_categories: "view" atrace_categories: "wm" atrace_categories: "am" atrace_categories: "input"
  atrace_apps: "{PKG}"
}} }} }}
data_sources {{ config {{ name: "android.surfaceflinger.frametimeline" }} }}
data_sources {{ config {{ name: "linux.process_stats" process_stats_config {{ scan_all_processes_on_start: true }} }} }}
"""
ADB = os.path.expanduser("~/Library/Android/sdk/platform-tools/adb")
DEV = ["-d"]  # the USB phone; --serial picks another device


def sh(cmd):
    return subprocess.run([ADB, *DEV, "shell", cmd], capture_output=True, text=True, check=True).stdout


def screen():
    return subprocess.run([ADB, *DEV, "exec-out", "uiautomator", "dump", "/dev/tty"], capture_output=True, text=True).stdout


# page background -> the tile placeholder (surfaceVariant) drawn on it, light and dark (Theme.kt)
PLACEHOLDER = {b"\xfb\xf6\xec\xff": b"\xf3\xea\xda\xff", b"\x1a\x15\x10\xff": b"\x2e\x27\x21\xff"}


def page_edge(raw):
    """The page background: the left edge at 12% of the height. In Immersive a photo covers it once the grid scrolls."""
    return raw[len(raw) - W * H * 4 + W * 4 * (H * 12 // 100):][:4]


def blank_share(raw, y1, y2, edge=None):
    """Share (%) of a screencap's rows y1..y2 (in % of the height) in the tile placeholder colour of the theme whose page background is [edge]."""
    top = len(raw) - W * H * 4  # header size differs between Android versions
    edge = edge or page_edge(raw)
    if edge not in PLACEHOLDER:
        sys.exit(f"Page background {edge.hex()} is not in PLACEHOLDER: add it (Theme.kt).")
    area = raw[top + W * 4 * (H * y1 // 100):top + W * 4 * (H * y2 // 100)]
    return area.count(PLACEHOLDER[edge]) * 4 * 100 / len(area)


SEEN = {}  # label -> where it was tapped; the view menu and its button never move


def text_xy(text, attr="text", cache=False):
    if not (cache and (text, attr) in SEEN):
        m = re.search(rf'{attr}="{re.escape(text)}"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', screen())
        if not m:
            sys.exit(f'"{text}" is not on the screen')
        x1, y1, x2, y2 = map(int, m.groups())
        SEEN[text, attr] = (x1 + x2) // 2, (y1 + y2) // 2
    return SEEN[text, attr]


def tap_text(text, attr="text", cache=False):
    sh("input tap %d %d" % text_xy(text, attr, cache))
    time.sleep(1.5)


def fling(n=4, up=True):
    a, b = (H * 3 // 4, H // 4) if up else (H // 4, H * 3 // 4)
    for _ in range(n):
        sh(f"input swipe {W // 2} {a} {W // 2} {b} 120")
        time.sleep(0.5)


def frames():
    out = sh(f"dumpsys gfxinfo {PKG}")
    num = lambda pat: float(re.search(pat, out).group(1))
    return {
        "frames": num(r"Total frames rendered: (\d+)"),
        "janky %": num(r"Janky frames: \d+ \(([\d.]+)%\)"),
        "p50 ms": num(r"50th percentile: (\d+)ms"),
        "p90 ms": num(r"90th percentile: (\d+)ms"),
        "p99 ms": num(r"99th percentile: (\d+)ms"),
    }


def cold_start():
    """First frame (am start -W) and timeline shown (Photos calls ReportDrawnWhen), in ms."""
    sh(f"am force-stop {PKG}")
    sh("logcat -c")
    first = int(re.search(r"TotalTime: (\d+)", sh(f"am start -W -n {PKG}/.MainActivity")).group(1))
    for _ in range(50):
        m = re.search(rf"Fully drawn {PKG}/\.MainActivity: \+(?:(\d+)s)?(\d+)ms", sh("logcat -d -e 'Fully drawn'"))
        if m:
            return first, int(m[1] or 0) * 1000 + int(m[2])
        time.sleep(0.2)
    return first, None


def native_mb():
    """The app's native heap (PSS, MB): thumbnails live there, so a bigger cache shows up here."""
    m = re.search(r"Native Heap:\s+(\d+)", sh(f"dumpsys meminfo {PKG}"))
    return round(int(m[1]) / 1024) if m else None


def blank_grid(caps=16):
    """Cold start, two fast flings, screencaps meanwhile: the worst share of the grid still blank (placeholder colour), in %.
    The caps hold personal photos, so they stay in memory and are deleted from the phone."""
    sh(f"am force-stop {PKG}")
    sh(f"am start -W -n {PKG}/.MainActivity")
    time.sleep(2.5)
    edge = page_edge(subprocess.run([ADB, *DEV, "exec-out", "screencap"], capture_output=True).stdout)  # at the top, before the flings
    swipe = f"input swipe {W // 2} {H * 4 // 5} {W // 2} {H // 5} 90"
    sh(f"({swipe}; {swipe}) & for i in $(seq {caps}); do screencap /data/local/tmp/memoria_cap$i.raw; done; wait")
    worst = 0.0
    for i in range(1, caps + 1):
        raw = subprocess.run([ADB, *DEV, "exec-out", "cat", f"/data/local/tmp/memoria_cap{i}.raw"], capture_output=True).stdout
        worst = max(worst, blank_share(raw, 15, 88, edge))  # between the top heading and the bottom bar
    sh("rm -f /data/local/tmp/memoria_cap*.raw")
    return round(worst, 1)


def diff_share(a, b, step=8):
    """Share (%) of sampled pixels that differ, between 10% and 90% of the screen height (the screen's own bars and clock left out)."""
    count = total = 0
    for y in range(H * 10 // 100, H * 90 // 100, step):
        o = y * W * 4
        ra, rb = a[o:o + W * 4], b[o:o + W * 4]
        for x in range(0, W * 4, 4 * step):
            total += 1
            count += ra[x:x + 4] != rb[x:x + 4]
    return count * 100 / total


def people_open(caps=12):
    """Cold start, then ms from tapping the People & pets head in Library to the first cap that shows the loaded screen (same pixels as the last cap).
    A cap takes ~150-300 ms, so ~150 is the lowest number it can show: "already drawn". The caps hold personal photos, so they stay in memory and are deleted from the phone."""
    start = cold_start()
    tap_text("Library", cache=True)
    x, y = text_xy(html.escape("People & pets"), cache=True)
    out = sh(f"(input tap {x} {y}; echo tap $(date +%s%N)) & for i in $(seq {caps}); do echo cap $i $(date +%s%N); screencap /data/local/tmp/memoria_cap$i.raw; done; wait")
    tap = int(re.search(r"tap (\d+)", out)[1])
    ms = {int(i): (int(ns) - tap) / 1e6 for i, ns in re.findall(r"cap (\d+) (\d+)", out)}
    raw = []
    for i in ms:
        b = subprocess.run([ADB, *DEV, "exec-out", "cat", f"/data/local/tmp/memoria_cap{i}.raw"], capture_output=True).stdout
        raw.append(b[-W * H * 4:])
    sh("rm -f /data/local/tmp/memoria_cap*.raw")
    final = raw[-1]
    shown = [i for i, r in zip(ms, raw) if ms[i] >= 0 and diff_share(r, final) < 1]
    sh("input keyevent KEYCODE_BACK")
    time.sleep(1)
    return start, (round(ms[shown[0]]) if shown else None)


def parse_load(log):
    """The first "library load: ..." line of the app's log as {step ms}, None if there is none. Check: python3 -m doctest bench/perf.py

    >>> parse_load("11-05 I Memoria: library load: people 25, albums 30, total 171")
    {'people ms': 25, 'albums ms': 30, 'total ms': 171}
    >>> parse_load("nothing here")
    """
    m = re.search(r"library load: (.+)", log)
    return {f"{k} ms": int(v) for k, v in re.findall(r"(\w+) (\d+)", m[1])} if m else None


def library_load(caps=12):
    """Cold start, tap Library while screencaps run. Per open: ms from the tap to the first screencap that shows Library with no blank cover tile.
    First open has no cached data, the second has. A cap takes ~150-300 ms, so ~150 is the lowest number it can show: "already drawn".
    The caps hold personal photos, so they stay in memory and are deleted from the phone.
    Also returns the app's own step times of the first Library load, from its log."""
    sh(f"am force-stop {PKG}")
    sh("logcat -c")
    sh(f"am start -W -n {PKG}/.MainActivity")
    time.sleep(2.5)
    result = []
    for n in range(2):
        m = re.search(r'text="Library"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', screen())
        if not m:
            sys.exit('"Library" is not on the screen')
        x1, y1, x2, y2 = map(int, m.groups())
        out = sh(f"(input tap {(x1 + x2) // 2} {(y1 + y2) // 2}; echo tap $(date +%s%N)) & for i in $(seq {caps}); do echo cap $i $(date +%s%N); screencap /data/local/tmp/memoria_cap$i.raw; done; wait")
        tap = int(re.search(r"tap (\d+)", out)[1])
        ms = {int(i): (int(ns) - tap) / 1e6 for i, ns in re.findall(r"cap (\d+) (\d+)", out)}
        blank = {}
        for i in ms:
            raw = subprocess.run([ADB, *DEV, "exec-out", "cat", f"/data/local/tmp/memoria_cap{i}.raw"], capture_output=True).stdout
            blank[i] = blank_share(raw, 10, 88)  # under the status bar, above the tabs
        sh("rm -f /data/local/tmp/memoria_cap*.raw")
        # the last cap is the loaded Library; its search bar is surfaceVariant too, so "blank" means more than that
        floor = blank[caps]
        late = max((i for i in ms if ms[i] >= 0 and blank[i] > floor + 1), default=0)
        # Photos, still on screen just after the tap, has less surfaceVariant than the loaded Library
        shown = [i for i in ms if i > late and ms[i] >= 0 and blank[i] >= floor - 1]
        result.append(round(ms[shown[0]]) if shown else None)
        if n == 0:
            steps = parse_load(sh("logcat -d -s Memoria"))
            tap_text("Photos")
    return result, steps


def see_all_xy(title):
    """Where the See all arrow (content description, no text) on a Library section's title line is: scroll down from the top until the title shows, above the tabs."""
    fling(3, up=False)
    for _ in range(5):
        s = screen()
        t = re.search(rf'text="{html.escape(title)}"[^>]*?bounds="\[\d+,(\d+)\]\[\d+,(\d+)\]"', s)
        if t and H * 12 // 100 < (int(t[1]) + int(t[2])) // 2 < H * 80 // 100:
            ty = (int(t[1]) + int(t[2])) // 2
            for m in re.finditer(r'content-desc="See all"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
                x1, y1, x2, y2 = map(int, m.groups())
                if abs((y1 + y2) // 2 - ty) < 60:
                    return (x1 + x2) // 2, (y1 + y2) // 2
        fling(1)
    sys.exit(f'"See all" for {title} is not on the screen')


def open_viewer():
    """Tap the first tile under the first day heading, or under the month's opener in Immersive; True once the viewer's Details button shows.
    A tile of similar photos opens its own screen, so then the next tile in the row is tried."""
    dump = screen()
    m = re.search(r'text="\w{3}, \d+ \w{3}[^"]*"[^>]*?bounds="\[\d+,\d+\]\[\d+,(\d+)\]"', dump) or re.search(r'content-desc="[^"]+, \d+ photos"[^>]*?bounds="\[0,\d+\]\[\d+,(\d+)\]"', dump)
    if not m:
        return False
    for x in (W // 6, W // 2, W * 5 // 6):
        sh(f"input tap {x} {int(m[1]) + W // 8}")
        time.sleep(1.5)
        if 'content-desc="Details"' in screen():
            return True
        sh("input keyevent KEYCODE_BACK")
        time.sleep(1)
    return False


def trace_start():
    out = subprocess.run([ADB, *DEV, "shell", f"perfetto --background --txt -c - -o {TRACE_ON_PHONE}"], input=TRACE_CONFIG, capture_output=True, text=True, check=True).stdout
    return int(re.search(r"\d+", out).group())


def trace_stop(pid):
    """Stops the recording we started (by its pid), pulls the file, returns its path."""
    sh(f"kill -INT {pid}")
    for _ in range(20):  # perfetto writes the file out before it exits
        if str(pid) not in sh(f"ps -p {pid} -o PID 2>/dev/null; true"):
            break
        time.sleep(0.5)
    os.makedirs("testdata/out", exist_ok=True)
    path = time.strftime("testdata/out/perf-%Y%m%d-%H%M%S.pftrace")
    subprocess.run([ADB, *DEV, "pull", TRACE_ON_PHONE, path], capture_output=True, check=True)
    sh(f"rm {TRACE_ON_PHONE}")
    return path


def measure(rows, name, action, reset=True):
    if f"{PKG}/" not in sh("dumpsys window | grep mCurrentFocus"):
        sys.exit("The app is not on screen any more; stopped so no tap lands elsewhere.")
    if reset:
        sh(f"dumpsys gfxinfo {PKG} reset")
    if action() is False:
        return
    time.sleep(1)
    rows.setdefault(name, []).append(frames())


def open_menu():
    """Opens the view menu, which stays open after a pick. The one check here saves a slow screen dump per pick."""
    tap_text("View options", "content-desc", cache=True)
    if 'text="Zoom"' not in screen():
        sys.exit("The view menu did not open.")


def pick(rows, name, level):
    """Picks [level] in the open view menu."""
    measure(rows, name, lambda: tap_text(level, cache=True))


def to_top():
    """Scrolls up until the top bar, with the view button, is back."""
    fling(4, up=False)  # undoes the scroll test, so fewer slow screen dumps
    for _ in range(12):
        if 'content-desc="View options"' in screen():
            return
        fling(1, up=False)
    sys.exit("Could not scroll back to the top.")


def zoom(rows):
    """The view menu's zoom picks, the first right after a cold start (the stutter in bugs.md); the menu opens before the frames reset."""
    open_menu()
    pick(rows, "Days > Months, after cold start", "Months")
    pick(rows, "Months > Years", "Years")
    pick(rows, "Years > Months", "Months")
    sh("input keyevent KEYCODE_BACK")  # closes the menu, so the fling scrolls
    time.sleep(1)
    measure(rows, "Months, scroll", fling)
    to_top()
    open_menu()
    pick(rows, "Months > Days", "Days")
    pick(rows, "Days > Years", "Years")
    pick(rows, "Years > Days", "Days")


def photos(rows):
    start = cold_start()
    rows.setdefault("Cold start", []).append({"first frame ms": start[0], "timeline ms": start[1]})
    measure(rows, "Photos, first scroll", fling, reset=False)  # frames since launch: the first-load stutter
    measure(rows, "Photos, scroll", fling)


def blank(rows):
    # frame times miss slow loading, so also count tiles still blank while the grid flies by
    rows.setdefault("Photos, blank on cold fling", []).append({"worst %": blank_grid()})


def open_scroll(rows, name, x, y):
    """Opens a screen from Library by a tap at x, y, scrolls it, goes back."""
    measure(rows, f"{name}, open + scroll", lambda: (sh(f"input tap {x} {y}"), time.sleep(1.5), fling(2)))
    sh("input keyevent KEYCODE_BACK")
    time.sleep(1)


def library(rows):
    measure(rows, "Library, open + scroll", lambda: (tap_text("Library"), fling(2)))


def covers(rows):
    (first, second), steps = library_load()
    rows.setdefault("Library, covers shown", []).append({"first open ms": first, "second open ms": second})
    rows.setdefault("Library, load steps", []).append(steps or {"total ms": None})


# The three below start on Library. The place to tap is found before the reset, so the scrolling to it is not counted.
def people(rows):
    open_scroll(rows, "People", *see_all_xy("People & pets"))


def places(rows):
    """The first open builds the scenes, the second has them. Then the page of the visible town with the most photos. No drag: it would save a new order."""
    x, y = see_all_xy("Places")
    sh("logcat -c")
    for name in ("Places, first open", "Places, second open"):
        measure(rows, name, lambda: (sh(f"input tap {x} {y}"), time.sleep(1.5)))
        if name == "Places, first open":
            measure(rows, "Places, first scroll", lambda: fling(3))
            measure(rows, "Places, scroll", lambda: (fling(3, up=False), fling(3)))
            built = [int(us) / 1000 for us in re.findall(r"scene built in (\d+) us", sh("logcat -d -s Memoria"))]
            rows.setdefault("Places, scenes built", []).append({"count": len(built), "sum ms": round(sum(built), 1), "worst ms": round(max(built, default=0), 1)})
            sh("input keyevent KEYCODE_BACK")
            time.sleep(1)
    # a card's note in the grid is its photo count alone
    _, tx, ty = max((int(n), int(x), int(y)) for n, x, y in re.findall(r'text="(\d+)"[^>]*?bounds="\[(\d+),(\d+)\]', screen()))
    measure(rows, "Place page, open", lambda: (sh(f"input tap {tx} {ty}"), time.sleep(1.5)))
    measure(rows, "Place page, scroll", lambda: (fling(3), fling(3, up=False)))


def favorites(rows):
    fling(3)  # the shortcuts are at the bottom
    open_scroll(rows, "Favorites", *text_xy("Favorites"))


def settings(rows):
    fling(3, up=False)
    open_scroll(rows, "Settings", *text_xy("Settings", "content-desc"))


def viewer(rows):
    def swipes():
        if not open_viewer():
            print("viewer did not open, skipped")
            return False
        for _ in range(3):
            sh(f"input swipe {W * 4 // 5} {H // 2} {W // 5} {H // 2} 150")
            time.sleep(0.8)

    n = len(rows.get("Viewer, open + 3 swipes", []))
    measure(rows, "Viewer, open + 3 swipes", swipes)
    if len(rows.get("Viewer, open + 3 swipes", [])) > n:  # no Back after: the next run force-stops anyway
        measure(rows, "Details, open", lambda: sh(f"input swipe {W // 2} {H * 7 // 10} {W // 2} {H * 3 // 10} 250"))


SCREENS = {"photos": (photos, blank), "zoom": (zoom,), "library": (library, covers), "people": (people,), "places": (places,), "favorites": (favorites,), "settings": (settings,), "viewer": (viewer,)}


def run(rows, trace=False, zoom_only=False):
    pid = trace_start() if trace else None
    cold_start()
    time.sleep(2)
    zoom(rows)
    if pid:
        print("trace:", trace_stop(pid))
    photos(rows)
    if zoom_only:
        return
    rows.setdefault("Memory after 8 flings", []).append({"native heap MB": native_mb()})
    library(rows)
    for title in ("Albums", "Places", "Categories"):
        open_scroll(rows, title, *see_all_xy(title))
    people(rows)
    favorites(rows)
    settings(rows)
    cold_start()  # Photos back at the top, for the viewer
    time.sleep(2)
    viewer(rows)
    blank(rows)
    covers(rows)


def main():
    global W, H
    p = argparse.ArgumentParser()
    p.add_argument("--runs", type=int, default=3)
    p.add_argument("--serial")
    p.add_argument("--trace", action="store_true")
    p.add_argument("--zoom", action="store_true", help="only cold start, the zoom picks and the Photos scroll (~1 min a run)")
    p.add_argument("--people", action="store_true", help="only the cold start and the People & pets open from cold start (~15 s a run)")
    p.add_argument("--screen", choices=SCREENS, help="only this screen, from its own cold start")
    a = p.parse_args()
    if a.serial:
        DEV[:] = ["-s", a.serial]

    package = sh(f"dumpsys package {PKG}")
    if "DEBUGGABLE" in package:
        sys.exit("A debug build is installed; its numbers mean little. Run `make release` first.")
    if "SystemForegroundService" in sh(f"dumpsys activity services {PKG}"):
        sys.exit("An index run is going. Pause it (Library) or let it finish, then run again.")
    W, H = map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])

    # compile with the baseline profile, as Android does a day after install, so every run starts the same; one screen skips it if done
    if not a.screen or "status=speed-profile" not in package:
        sh(f"am start -W -n {PKG}/.MainActivity")
        sh(f"am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE -n {PKG}/androidx.profileinstaller.ProfileInstallReceiver")
        print("compile:", sh(f"cmd package compile -f -m speed-profile {PKG}").strip())

    rows = {}
    for i in range(a.runs):
        print(f"run {i + 1}/{a.runs}")
        if a.screen:
            if a.screen != "photos":  # it does its own cold start
                cold_start()
                time.sleep(2)
            if a.screen in ("people", "places", "favorites", "settings"):
                tap_text("Library")
            for part in SCREENS[a.screen]:
                part(rows)
        elif a.people:
            start, ms = people_open()
            rows.setdefault("Cold start", []).append({"first frame ms": start[0], "timeline ms": start[1]})
            rows.setdefault("People & pets, open", []).append({"tap to shown ms": ms})
        else:
            run(rows, trace=a.trace and i == 0, zoom_only=a.zoom)

    print(f"\nmedian of {a.runs} runs")
    for name, runs in rows.items():
        vals = {k: [r[k] for r in runs if r.get(k) is not None] for k in runs[0]}
        # run 1 starts with no saved tiles (a fresh install), later runs find them on disk: the median hides that
        runs_blank = f"  runs {[r['worst %'] for r in runs]}" if name == "Photos, blank on cold fling" else ""
        print(f"{name:26}", "  ".join(f"{k} {statistics.median(v):g}" if v else f"{k} -" for k, v in vals.items()) + runs_blank)


if __name__ == "__main__":
    main()
