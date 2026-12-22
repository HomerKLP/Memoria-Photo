#!/usr/bin/env python3
"""Render testdata/demo/demo.gif (git-ignored, 15 MB): one phone, one take, drawn with the mockup's own screens.

Needs Brave, the AI portraits in testdata/demo/ai/ and the CC0 photos in testdata/demo/cc0/ (both git-ignored):
`uv run --no-project --with pillow --with numpy --with websockets bench/demo_gif.py`.
"""
import base64
import io
import json
import socket
import subprocess
import tempfile
import time
from concurrent.futures import ProcessPoolExecutor, ThreadPoolExecutor
from pathlib import Path
from urllib.request import urlopen

import numpy as np
from PIL import GifImagePlugin, Image
from websockets.sync.client import connect

ROOT = Path(__file__).resolve().parent.parent
DEMO = ROOT / "testdata/demo"
FONTS = ROOT / "app/src/main/res/font"
BRAVE = "/Applications/Brave Browser.app/Contents/MacOS/Brave Browser"
W, H, LENGTH, SMOOTH = 880, 720, 16, 11.72
# [the moment, how long it shows in hundredths of a second]: 25 frames a second, and 50 (the most a GIF can do) from SMOOTH on, where the ending starts
TIMES = [(i / 25, 4) for i in range(round(SMOOTH * 25))] + [(SMOOTH + i / 50, 2) for i in range(round((LENGTH - SMOOTH) * 50))]
# Flat colors that stay exact in every palette.
FIXED = ["#EEE4D3", "#FBF6EC", "#F3EADA", "#E4D6BF", "#2B2118", "#6F604F", "#8E5008", "#F3DCB2", "#FFFFFF", "#1F1A16"]

CSS = f"""
@font-face {{ font-family: Onest; font-weight: 400; src: url(file://{FONTS}/onest_regular.ttf); }}
@font-face {{ font-family: Onest; font-weight: 500; src: url(file://{FONTS}/onest_medium.ttf); }}
@font-face {{ font-family: Onest; font-weight: 700; src: url(file://{FONTS}/onest_bold.ttf); }}
html, body {{ margin: 0; padding: 0; overflow: hidden; }}
#stage {{ position: fixed; inset: 0; z-index: 99; width: {W}px; height: {H}px; background: var(--page); color: var(--fg); }}
.say {{ position: absolute; left: 64px; top: 0; width: 400px; height: {H}px; display: grid; align-content: center; gap: 16px; }}
.say b {{ font: 700 44px/1.15 var(--display); letter-spacing: -.01em; }}
.say span {{ font-size: 20px; line-height: 1.4; color: var(--muted); }}
/* 31/36 of the mockup's phone: its screen is 310 px wide and starts on a whole pixel, or photos and edges blur. */
#stage .phone {{ position: absolute; left: 488.4px; top: 24.4px; zoom: 1; box-shadow: none; transform: scale(calc(31 / 36)); transform-origin: 0 0; }}
/* The phone's frame once more, on top: Brave leaves old pixels at the screen's edge when a screen slides in */
#frame {{ position: absolute; box-sizing: border-box; left: 488px; top: 24px; width: 328px; height: 672px; border: 10px solid #1F1A16; border-radius: 37px; }}
#stage .phone > .status {{ position: absolute; left: 0; right: 0; top: 0; z-index: 6; }}
#ask .status {{ visibility: hidden; }} /* the phone's own stays while screens slide */
#stage .pages > div {{ overflow: hidden; }}
#wall {{ padding-top: 30px; }}
#clip {{ margin-top: 30px; overflow: hidden; }} /* the Library ends under the status bar, Immersive photos go behind it */
#lib {{ position: relative; }}
#block {{ position: relative; height: 482px; }}
#block .tile, #block .shot {{ position: absolute; }}
#block .tile {{ width: 119.33px; height: 119.33px; }}
#block .shot {{ overflow: hidden; }}
#block .dur {{ font-size: inherit; }}
#block .dur svg.i {{ width: 1.27em; height: 1.27em; }}
#block .label {{ position: absolute; left: 0; right: 0; top: 214px; text-align: center; }}
#block .label span {{ display: inline-block; padding: 8px 20px; border-radius: 20px; background: var(--accent-soft); font-size: 18px; font-weight: 500; }}
#ask {{ position: absolute; inset: 0; z-index: 4; background: var(--bg); display: flex; flex-direction: column; }}
.known .face:nth-child(even) {{ transform: scaleX(-1); }}
#tap {{ position: absolute; z-index: 5; width: 56px; height: 56px; margin: -28px; border-radius: 50%; background: rgba(255, 255, 255, .55); box-shadow: 0 0 0 2px rgba(43, 33, 24, .3); }}
#cam {{ position: absolute; left: 0; top: 0; width: {W}px; height: {H}px; transform-origin: 652px 360px; }}
#icon {{ position: absolute; left: 352px; top: 200px; width: 176px; height: 176px; overflow: hidden; }}
#icon svg {{ display: block; width: 100%; height: 100%; }}
.name, .motto, .chips {{ position: absolute; left: 0; right: 0; text-align: center; }}
.name {{ top: 404px; font: 700 56px/1.2 var(--display); letter-spacing: -.01em; }}
.name span {{ color: var(--accent); font-weight: 500; }}
.motto {{ top: 480px; font-size: 24px; color: var(--muted); }}
#stage .chips {{ top: 548px; display: flex; justify-content: center; gap: 12px; padding: 0; }}
.chips span {{ height: 44px; line-height: 44px; padding: 0 20px; border-radius: 22px; background: var(--accent-soft); font-size: 18px; font-weight: 500; }}
"""

JS = """
const ai = n => `url(file://%(demo)s/ai/${n}.png)`, cc0 = n => `url(file://%(demo)s/cc0/${n}.jpg) center / cover`;
// The middle of each head in its portrait (x, y as shares of the picture).
const FOCUS = {aurelius: [.47, .29], faraday: [.517, .175], dostoevsky: [.375, .283], darwin: [.47, .184], nietzsche: [.375, .19],
  tesla: [.483, .30], verne: [.50, .30], schrodinger_cat: [.57, .49]};
const pic = (n, w, h, zoom, tx = .5, ty = .5) => {
  const [fx, fy] = FOCUS[n], size = Math.max(w, h) * zoom;
  const at = (target, focus, room) => Math.min(0, Math.max(room, target - focus * size));
  return `${ai(n)} ${at(w * tx, fx, w - size)}px ${at(h * ty, fy, h - size)}px / ${size}px ${size}px`;
};
const head = (n, s, zoom) => `<div class="face" style="--s:${s}px;background:${pic(n, s, s, zoom)}"></div>`;
const shot = n => isNaN(n) ? pic(n, 120, 120, 1.25) : cc0(n);
const arrow = '<a class="row-end"><svg class="i"><use href="#i-chevron"/></svg></a>';
const stage = document.createElement("div");
stage.id = "stage";
document.body.append(stage); // the page stays: its icon sprite is in it
const $ = s => stage.querySelector(s), $$ = s => [...stage.querySelectorAll(s)];

stage.innerHTML = [["Every month<br>opens with<br>a cover", "The Immersive layout, edge to edge"], ["Similar photos<br>become one tile", "The best one stays on top"],
  ["Finds your<br>people<br>on its own", "Faces are grouped on your phone"], ["Not sure?<br>It asks you", "Unsure faces wait for your Yes or No"]]
  .map(([a, b]) => `<div class="say"><b>${a}</b><span>${b}</span></div>`).join("");

// The phone: Photos and Library side by side, as in the mockup's mid-swipe figure
const phone = document.querySelector("#tabs-swipe .phone");
const bar = document.querySelector("#page-photos .appbar").outerHTML, lib = document.querySelector("#library .phone"), ask = document.querySelector("#recognize .phone");
const cam = document.createElement("div"); // the phone and its frame, which fade together
cam.id = "cam";
cam.append(phone);
cam.insertAdjacentHTML("beforeend", `<div id="frame"></div>`);
stage.append(cam);

// Photos, Immersive. The top bar is the list's first item, like in the app, so it scrolls away.
const CELL = 120.33, at = i => [i %% 3 * CELL, Math.floor(i / 3) * CELL];
const opener = (name, cover, n) => `<div class="opener" style="background:${cc0(cover)}"><b>${name}</b><span>2026 · ${n} photos</span></div>`;
$("#swipe-photos").innerHTML = `<div id="wall">${bar}
  <div class="grid">${opener("December", "07", 6)}${["08", "05", "schrodinger_cat", "12", "31", "40"].map(n => `<div class="tile" style="background:${shot(n)}"></div>`).join("")}</div>
  <div class="grid" style="margin:12px 0 1px">${opener("October", "11", 12)}</div>
  <div id="block">${["26", "verne", "44", "36", "20", "42", "16", "10", "dostoevsky", "23"].map(n => `<div class="tile" style="background:${shot(n)}"></div>`).join("")}
    <div class="shot" id="back" style="background:${cc0("32")};background-size:auto 114%%;background-position:26%% 60%%"></div>
    <div class="shot" id="front" style="background:${cc0("32")};background-position:22%% 50%%"><span class="dur">2<svg class="i"><use href="#i-stack"/></svg></span></div>
    <div class="label"><span>2 similar photos</span></div></div></div>`;
const others = $$("#wall .opener, #wall .tile"), movers = $$("#block .tile");

// Library: the title scrolls away with the list too
const list = lib.querySelector(".scroll");
list.prepend(lib.querySelector(".appbar"));
list.querySelector(".row").innerHTML = [["aurelius", "Marcus", 1.7], ["faraday", "Michael", 2.7], ["dostoevsky", "Fyodor", 2], ["schrodinger_cat", "Schrod", 2.4], ["darwin", "Charles", 2.9]]
  .map(([n, name, z]) => `<div class="person">${head(n, 72, z)}${name}</div>`).join("") + arrow;
list.querySelector(".row").insertAdjacentHTML("afterend", `<div class="review"><div class="stack">${[["nietzsche", 4], ["darwin", 2.9], ["tesla", 1.9]].map(([n, z]) => head(n, 36, z)).join("")}</div>
  <div class="review-text"><b>Help recognize</b><span>24 faces to check</span></div><button class="pill-btn">Review</button></div>`);
const cover = (n, name, count) => `<div class="place" style="background:linear-gradient(transparent 30%%, rgba(0,0,0,.7)), ${isNaN(n) ? pic(n, 96, 116, 1.2) : cc0(n)}"><b>${name}</b><span>${count}</span></div>`;
list.querySelector("#albums").innerHTML = [["", "Camera", "1,412"], ["14", "Trips", "214"], ["31", "Recipes", "96"], ["01", "Summer", "58"]]
  .map(([n, name, c]) => `<div><div class="cov" style="background:${n ? cc0(n) : ai("mountain") + " center / cover"}"></div><div><b>${name}</b><span>${c}</span></div></div>`).join("") + arrow;
list.querySelector("#places").innerHTML = [["11", "Rome", "128"], ["12", "Budapest", "96"], ["34", "Québec", "74"]].map(a => cover(...a)).join("") + arrow;
list.querySelector("#library-categories").innerHTML = [["schrodinger_cat", "Pets", "412"], ["36", "Food", "174"], ["10", "Night", "44"], ["35", "Flowers", "12"]].map(a => cover(...a)).join("") + arrow;
$("#swipe-library").innerHTML = `<div id="clip"><div id="lib"></div></div>`;
$("#lib").append(...list.childNodes);

// Help recognize, a screen over both tabs
const old = ask.querySelector(".scroll");
const question = (n, name, zoom, tx, ty, s, z) => {
  const el = old.cloneNode(true), size = 328 * zoom, [fx, fy] = FOCUS[n];
  el.querySelector(".context").style.background = pic(n, 328, 246, zoom, tx, ty);
  const x = Math.min(0, Math.max(328 - size, 328 * tx - fx * size)) + fx * size, y = Math.min(0, Math.max(246 - size, 246 * ty - fy * size)) + fy * size;
  el.querySelector(".box").style.cssText = `left:${x - s / 2}px;top:${y - s * .55}px;width:${s}px;height:${s * 1.1}px`;
  el.querySelector("#ask-face").outerHTML = head(n, 88, z);
  el.querySelector("#known").innerHTML = [.8, 1, 1.25, .9, 1.1].map(k => head(n, 40, z * k)).join("");
  el.querySelector("p").textContent = `Is this ${name}?`;
  el.style.cssText = "position:absolute;left:0;right:0;top:92px";
  return el;
};
const qs = [question("darwin", "Charles", 1.3, .5, .4, 80, 2.9), question("dostoevsky", "Fyodor", 1.05, .42, .45, 96, 2)];
old.replaceWith(Object.assign(document.createElement("div"), {className: "scroll"}), ...qs);
const page = document.createElement("div");
page.id = "ask";
page.append(...ask.childNodes);
phone.append(page);
phone.insertAdjacentHTML("beforeend", `<div id="tap"></div>`);

// The end: the Camera album's photo leaves the phone for the middle, and turns into the icon (ic_launcher_foreground.xml's art)
stage.insertAdjacentHTML("beforeend", `<div id="icon"><svg viewBox="0 0 108 108"><defs><linearGradient id="honey" x2="0" y2="1"><stop stop-color="#F6C65B"/><stop offset="1" stop-color="#D98E1C"/></linearGradient></defs>
    <rect width="108" height="108" fill="url(#honey)"/><rect id="water" width="108" height="46" fill="#C47A14"/>
    <circle id="sun" cx="54" r="7" fill="#FFF6E2"/>
    <path id="ridge" fill="#3A2410" stroke="#3A2410" stroke-linejoin="round"/><path id="mirror" fill="#3A2410"/>
    <g stroke="#FFF6E2" stroke-opacity=".8" stroke-width="3" stroke-linecap="round">${["M36 72h14", "M58 78h16", "M44 85h12"].map(d => `<path class="wave" d="${d}"/>`).join("")}</g>
    <image id="photo" width="108" height="108" href="file://%(demo)s/ai/mountain.png"/></svg></div>
  <div class="name">Memoria <span>Photo</span></div><div class="motto">All on your phone</div>
  <div class="chips"><span>No cloud</span><span>No account</span><span>No trackers</span></div>`);

// The mockup's one curve, cubic-bezier(.2, 0, 0, 1), and a calm in-out for long moves.
const bez = p => { let a = 0, b = 1; for (let i = 0; i < 24; i++) { const u = (a + b) / 2; 3 * u * (1 - u) ** 2 * .2 + u ** 3 < p ? a = u : b = u; } return 3 * a * a * (1 - a) + a ** 3; };
const span = (t, from, len) => Math.min(1, Math.max(0, (t - from) / len));
const calm = p => p * p * p * (p * (6 * p - 15) + 10);
const mix = (a, b, p) => a + (b - a) * p;
const K = 31 / 36, whole = v => Math.round(v * K) / K; // a list moves by whole pixels, or its photos blur
const rise = (el, p, by = 16) => { el.style.opacity = p; el.style.transform = `translateY(${mix(by, 0, p)}px)`; };
const spot = el => { const b = el.getBoundingClientRect(), p = phone.getBoundingClientRect(); return [(b.left + b.width / 2 - p.left) / K - 10, (b.top + b.height / 2 - p.top) / K - 10]; };
const says = $$(".say"), SAY = [-1, 2.6, 5.9, 8.8, 11.05], waves = $$(".wave"), chips = $$(".chips span"), yes = $("#ask .yes"), count = $("#ask .title span"), review = $("#lib .pill-btn");
const LIB = $("#lib .review").offsetTop - 14; // the Library stops with Help recognize on top

// The photo's ridge and its reflection as [x, ridge y, reflection y], in the icon's 108 units, and where each point goes in the icon
const RIDGE = [[0, 53.1, 70], [8.6, 49.7, 73.6], [17.2, 44.9, 78.6], [25.8, 38.4, 85.1], [35.1, 31.7, 92], [43.1, 37.8, 85.3], [48.2, 41.9, 81.4], [54, 45.7, 76.9],
  [59.4, 41.9, 81.1], [64.6, 37.9, 85.2], [72.9, 31.3, 92.2], [81.8, 38.2, 85.3], [90.4, 44.4, 78.8], [99, 49.4, 73.8], [108, 52.5, 69.9]];
const ends = [[0, 12, 64, 64], [35.1, 35, 36, 92], [54, 54, 54, 74], [72.9, 73, 36, 92], [108, 96, 64, 64]];
const drawn = RIDGE.map(([x]) => { const i = Math.max(1, ends.findIndex(e => e[0] >= x)), [a, b] = [ends[i - 1], ends[i]], p = (x - a[0]) / (b[0] - a[0]); return [1, 2, 3].map(j => mix(a[j], b[j], p)); });
// Heights move first, widths after: the slopes reach the shore while they still touch the sides, so no cut-off edge shows
const outline = (p, y, shore) => {
  const down = span(p, 0, .6), inward = span(p, .5, .5);
  return "M" + RIDGE.map((a, i) => `${mix(a[0], drawn[i][0], inward)} ${mix(a[y], drawn[i][y], down)}`).join("L") + `L${mix(108, 96, inward)} ${shore}L${mix(0, 12, inward)} ${shore}Z`;
};
let from = [0, 0, 1]; // the Camera cover in Library: [center x, center y, size]

// Draws the moment [t], in seconds. Returns a key that changes with the picture.
window.render = t => {
  const key = [], k = v => (key.push(v.toFixed(4)), v);
  says.forEach((el, i) => {
    const come = i ? bez(k(span(t, SAY[i] + .2, .4))) : 1, go = k(span(t, SAY[i + 1], .2));
    el.style.opacity = come * (1 - go);
    el.style.transform = `translateY(${mix(24, 0, come) - 16 * go}px)`;
  });

  $("#wall").style.transform = `translateY(${-k(whole(calm(span(t, .7, 1.8)) * 500))}px)`;
  const lift = k(calm(span(t, 2.8, .5))), join = k(calm(span(t, 3.45, .55))), tag = k(span(t, 3.9, .2)), home = k(calm(span(t, 4.9, .55))), dim = k(span(t, 2.8, .28) * (1 - span(t, 5.1, .28)));
  // [center x, center y, size, turn] at each stop: its tile, side by side, stacked, the one tile
  const put = (el, stops) => {
    const [x, y, s, r] = [0, 1, 2, 3].map(j => mix(mix(mix(stops[0][j], stops[1][j], lift), stops[2][j], join), stops[3][j], home));
    el.style.cssText += `;left:${x - s / 2}px;top:${y - s / 2}px;width:${s}px;height:${s}px;font-size:${s * .092}px;transform:rotate(${r}deg);border-radius:${16 * lift * (1 - home)}px`;
  };
  const tile = i => [at(i)[0] + 59.67, at(i)[1] + 59.67, 119.33, 0];
  put($("#front"), [tile(0), [94, 60, 160, 0], [174, 60, 250, 0], tile(0)]);
  put($("#back"), [tile(1), [266, 60, 160, 0], [188, 46, 250, 4], tile(0)]);
  $("#block .dur").style.opacity = tag;
  $("#block .label").style.opacity = tag * (1 - span(t, 4.8, .15));
  others.forEach(el => el.style.opacity = 1 - .8 * dim);
  movers.forEach((el, i) => { const [a, b] = [at(i + 2), at(i + 1)]; el.style.left = mix(a[0], b[0], home) + "px"; el.style.top = mix(a[1], b[1], home) + "px"; });

  const swipe = k(calm(span(t, 5.85, .55)));
  phone.style.setProperty("--p", whole(swipe * 360) / 360);
  $("#lib").style.transform = `translateY(${-k(whole(calm(span(t, 7.2, .8)) * LIB))}px)`;

  const push = k(bez(span(t, 8.8, .45)) * (1 - calm(span(t, 11.05, .45))));
  page.style.transform = `translateX(${whole(360 * (1 - push))}px)`;
  $(".pages").style.setProperty("--p", whole((swipe + push / 4) * 360) / 360); // the screen below moves a quarter, like in the app
  const next = k(span(t, 10.55, .28));
  qs[0].style.opacity = 1 - span(next, 0, .5);
  qs[1].style.opacity = span(next, .5, .5);
  count.textContent = next < .5 ? "3 of 24" : "4 of 24";

  // The finger: drags the tab over, taps Review, taps Yes
  const press = (from, len) => k(span(t, from, .12) * (1 - span(t, from + len, .15)));
  const drag = press(5.7, .7), one = press(8.45, .25), two = press(10.2, .25);
  review.style.transform = `scale(${1 - .05 * one})`;
  yes.style.transform = `scale(${1 - .04 * two})`;
  const [x, y] = drag ? [mix(300, 70, swipe), 470] : t < 9.5 ? spot(review) : spot(yes);
  $("#tap").style.cssText = `left:${x}px;top:${y}px;opacity:${drag + one + two};transform:scale(${1.25 - .25 * (drag + one + two)})`;

  // The photo leaves the Library for the icon's place, in one move, while the phone steps back
  const go = k(calm(span(t, 11.72, .95))), gone = k(calm(span(t, 11.76, .6))), size = mix(from[2] / 176, 1, go);
  cam.style.opacity = 1 - gone;
  cam.style.transform = gone ? `scale(${1 - .06 * gone})` : "";
  $("#lib .cov").style.opacity = go ? 0 : 1;
  $("#icon").style.cssText = `opacity:${go ? 1 : 0};transform:translate(${mix(from[0] - 440, 0, go)}px,${mix(from[1] - 288, 0, go)}px) scale(${size});border-radius:${mix(16 * K, 40, go) / size}px`;
  // On the last part of the way it fades to the drawing, whose ridge starts as the photo's and ends as the icon's.
  const melt = k(calm(span(t, 12.25, .6))), shape = k(calm(span(t, 12.3, .7))), sun = k(calm(span(t, 12.7, .9)));
  $("#photo").style.opacity = 1 - melt;
  $("#ridge").setAttribute("d", outline(shape, 1, mix(62.4, 64, shape)));
  $("#ridge").setAttribute("stroke-width", 6 * shape);
  $("#mirror").setAttribute("d", outline(shape, 2, mix(62.4, 64, shape)));
  $("#mirror").setAttribute("opacity", mix(.8, .3, shape));
  $("#water").setAttribute("y", mix(62.4, 64, shape));
  $("#sun").setAttribute("cy", mix(57, 35, sun));
  waves.forEach((w, i) => { const p = bez(k(span(t, 13.3 + i * .1, .4))); w.style.opacity = p; w.style.transform = `translateX(${mix(-6, 0, p)}px)`; });
  rise($(".name"), bez(k(span(t, 12.95, .5))));
  rise($(".motto"), bez(k(span(t, 13.15, .5))));
  chips.forEach((c, i) => rise(c, bez(k(span(t, 13.55 + i * .2, .4))), 8));
  const out = k(1 - span(t, %(length)s - .28, .28));
  if (out < 1) ["#icon", ".name", ".motto"].map($).concat(chips).forEach(el => el.style.opacity = out);
  return key.join();
};
render(11.7);
{ const b = $("#lib .cov").getBoundingClientRect(); from = [b.left + b.width / 2, b.top + b.height / 2, b.width]; }
"""


def capture(page: Path, tmp: Path, part: list[tuple[float, int]]) -> list[tuple[Image.Image, int]]:
    """These moments as (picture, hundredths of a second). A frame that equals the last one makes it longer."""
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        port = s.getsockname()[1]
    brave = subprocess.Popen([BRAVE, "--headless=new", "--disable-gpu", "--ui-disable-partial-swap", "--disable-partial-raster", f"--user-data-dir={tmp}/brave{part[0][0]}",
                              f"--remote-debugging-port={port}", "about:blank"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        for _ in range(60):
            try:
                tab = next(t for t in json.load(urlopen(f"http://127.0.0.1:{port}/json/list")) if t["type"] == "page")
                break
            except Exception:
                time.sleep(0.5)
        else:
            raise SystemExit("Brave did not start")
        with connect(tab["webSocketDebuggerUrl"], max_size=None) as ws:
            n = 0

            def cdp(method, **params):
                nonlocal n
                n += 1
                ws.send(json.dumps({"id": n, "method": method, "params": params}))
                while (m := json.loads(ws.recv())).get("id") != n:
                    pass
                return m["result"]

            def js(code):
                r = cdp("Runtime.evaluate", expression=code, awaitPromise=True)
                if "exceptionDetails" in r:
                    raise SystemExit(r["exceptionDetails"]["exception"].get("description"))
                return r["result"].get("value")

            def grab():
                return Image.open(io.BytesIO(base64.b64decode(cdp("Page.captureScreenshot", format="png", optimizeForSpeed=True)["data"]))).convert("RGB")

            def settled():
                """The page as drawn now, once two pictures in a row match: the first one after a change can miss parts, and then it blinks."""
                last = None
                while last != (last := grab()):
                    pass
                return last

            cdp("Emulation.setDeviceMetricsOverride", width=W, height=H, deviceScaleFactor=1, mobile=False)
            cdp("Page.navigate", url=f"file://{page}")
            time.sleep(4)  # the page, its fonts and the 1254 px portraits
            js("document.fonts.ready.then(() => 1)")
            for t in (0, 2.6, 4.5, 6.2, 8.3, 10, 11, 12.2, 13, 16):  # every screen once before the real pass, so its pictures are decoded
                js(f"render({t})")
                settled()
            frames, last = [], None
            for t, cs in part:
                key = js(f"render({t})")
                if key == last:
                    frames[-1][1] += cs
                else:
                    frames.append([settled(), cs])
                last = key
            return frames
    finally:
        brave.terminate()


DOTS = 8  # how far the dot pattern moves a color, of 255
BAYER = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16 - 0.47
FLAT = np.array([[int(c[i:i + 2], 16) for i in (1, 3, 5)] for c in FIXED], np.uint8)


def block(last: Image.Image | None, picture: Image.Image, cs: int) -> bytes:
    """One GIF frame: only the pixels that changed, with 255 colors picked for just those. Index 255 means "unchanged"."""
    new = np.asarray(picture)
    changed = np.ones((H, W), bool) if last is None else (new != np.asarray(last)).any(-1)
    if not changed.any():
        changed[0, 0] = True
    ys, xs = np.where(changed)
    x0, y0, x1, y1 = int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1
    room = 255 - len(FLAT)
    found = Image.fromarray(new[changed][None]).quantize(room, method=Image.Quantize.MEDIANCUT, kmeans=1).getpalette()[:room * 3]
    pal = Image.new("P", (1, 1))
    pal.putpalette((FLAT.flatten().tolist() + found + [0] * 768)[:765] + FLAT[0].tolist())  # 255 looks like the background, never black: dark pixels would pick it
    dots = np.tile(BAYER, (H // 4, W // 4))[..., None] * DOTS  # a fixed dot pattern hides color steps and does not shimmer
    out = np.asarray(picture.quantize(palette=pal, dither=Image.Dither.NONE)).copy()
    colors = np.array(pal.getpalette(), np.int16).reshape(-1, 3)
    if np.abs(colors[out[changed]] - new[changed]).mean() > 2:  # one photo fits in 255 colors, a screen full of them does not
        out = np.asarray(Image.fromarray(np.clip(new + dots, 0, 255).astype(np.uint8)).quantize(palette=pal, dither=Image.Dither.NONE)).copy()
    out[out == 255] = 0
    for i, c in enumerate(FLAT):  # Pillow's color search is not exact
        out[(new == c).all(-1)] = i
    out[~changed] = 255
    im = Image.fromarray(out[y0:y1, x0:x1], "P")
    im.putpalette(pal.getpalette())
    return b"".join(GifImagePlugin.getdata(im, (x0, y0), duration=cs * 10, disposal=1, transparency=255, include_color_table=True))



def encode(frames: list[tuple[Image.Image, int]], target: Path) -> None:
    pictures = [p for p, _ in frames]
    with ProcessPoolExecutor(4) as pool:
        blocks = list(pool.map(block, [None, *pictures[:-1]], pictures, [cs for _, cs in frames], chunksize=8))
    with open(target, "wb") as out:
        out.write(b"GIF89a" + W.to_bytes(2, "little") + H.to_bytes(2, "little") + b"\x70\x00\x00")
        out.write(b"\x21\xff\x0bNETSCAPE2.0\x03\x01\x00\x00\x00")  # loop forever
        out.writelines(blocks)
        out.write(b";")


def main(tmp: Path) -> None:
    html = (ROOT / "docs/design.html").read_text()
    html = "\n".join(l for l in html.split("\n") if "fonts.googleapis.com" not in l)
    page = tmp / "demo.html"
    js = JS % {"demo": DEMO, "length": LENGTH}
    page.write_text(html.replace("</head>", f"<style>{CSS}</style></head>").replace("</body>", f"<script>{{{js}}}</script></body>"))
    t, quarter = time.time(), -(-len(TIMES) // 4)
    with ThreadPoolExecutor(4) as pool:  # a browser per quarter
        frames = [f for part in pool.map(lambda i: capture(page, tmp, TIMES[quarter * i:quarter * (i + 1)]), range(4)) for f in part]
    # The loop's seam: the first picture fades in last, so the file's first frame (the still preview) is a full one.
    frames += [[Image.blend(Image.new("RGB", (W, H), FIXED[0]), frames[0][0], (f + 1) / 8), 4] for f in range(7)]
    print(f"{len(frames)} frames drawn in {time.time() - t:.0f} s")
    target = DEMO / "demo.gif"
    encode(frames, target)
    with Image.open(target) as im:  # the check: it opens, loops, and lasts as long as the frames
        total = sum(im.seek(i) or im.info["duration"] for i in range(im.n_frames)) / 1000
        want = sum(cs for _, cs in frames) / 100
        assert im.size == (W, H) and im.info["loop"] == 0 and abs(total - want) < 0.1, (im.size, im.info, total, want)
    print(f"{target.relative_to(ROOT)}: {total:.1f} s, {target.stat().st_size / 1e6:.1f} MB, {time.time() - t:.0f} s in all")


if __name__ == "__main__":
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
        main(Path(t))
