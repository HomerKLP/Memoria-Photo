#!/usr/bin/env python3
"""Render docs/img/library-top.png and library-bottom.png: the mockup's Library filled with the AI demo portraits.

Needs Brave and the portraits in testdata/demo/ai/ (git-ignored): `uv run --with pillow --with websockets bench/library_pictures.py`.
Change the fill below when the Library design changes. The pictures say they are AI-generated in the README.
"""
import base64
import io
import json
import socket
import subprocess
import tempfile
import time
from pathlib import Path
from urllib.request import urlopen

from PIL import Image, ImageDraw
from websockets.sync.client import connect

ROOT = Path(__file__).resolve().parent.parent
AI = ROOT / "testdata/demo/ai"
FONTS = ROOT / "app/src/main/res/font"
BRAVE = "/Applications/Brave Browser.app/Contents/MacOS/Brave Browser"

CSS = f"""
@font-face {{ font-family: Onest; font-weight: 400; src: url(file://{FONTS}/onest_regular.ttf); }}
@font-face {{ font-family: Onest; font-weight: 500; src: url(file://{FONTS}/onest_medium.ttf); }}
@font-face {{ font-family: Onest; font-weight: 700; src: url(file://{FONTS}/onest_bold.ttf); }}
html, body {{ margin: 0; padding: 0; overflow: hidden; background: transparent; }}
.phone {{ position: fixed; left: 0; top: 0; z-index: 99; zoom: 1; width: 360px; height: 800px; border: 0; border-radius: 0; box-shadow: none; }}
.status {{ background: var(--bg); position: relative; z-index: 2; }}
"""

JS = """
const ai = n => `url(file://%(ai)s/${n}.png)`;
// Where each face sits in its portrait (x, y as shares of the picture). pic() puts it near the tile's middle, as far as the picture allows.
const FOCUS = {aurelius: [.50, .30], faraday: [.43, .17], dostoevsky: [.40, .30], darwin: [.51, .15], rontgen: [.67, .22],
  tesla: [.45, .30], verne: [.50, .35], socrates: [.50, .30], nietzsche: [.27, .20], schrodinger_cat: [.60, .50]};
const pic = (n, w, h, zoom, ty = .5) => {
  const [fx, fy] = FOCUS[n], size = Math.max(w, h) * zoom;
  const at = (target, focus, room) => Math.min(0, Math.max(room, target - focus * size));
  return `${ai(n)} ${at(w / 2, fx, w - size)}px ${at(h * ty, fy, h - size)}px / ${size}px ${size}px`;
};
const face = (n, s = 72, zoom = 1.6) => `<div class="face" style="--s:${s}px;background:${pic(n, s, s, zoom)}"></div>`;
const lib = document.querySelector("#library .phone");
document.body.append(lib); // the page stays: its icon sprite is in it
const scroll = lib.querySelector(".scroll");
scroll.prepend(lib.querySelector(".appbar")); // the title scrolls away with the list, like the app
const arrow = '<a class="row-end"><svg class="i"><use href="#i-chevron"/></svg></a>';

// People & pets
const people = [["aurelius", "Marcus"], ["faraday", "Michael"], ["dostoevsky", "Fyodor"], ["schrodinger_cat", "Schrod"], ["darwin", "Charles"]];
lib.querySelector(".row").innerHTML = people.map(([n, name]) => `<div class="person">${face(n)}${name}</div>`).join("") + arrow;

const review = `<div class="review"><div class="stack">${["nietzsche", "darwin", "tesla"].map(n => face(n, 36, 2.2)).join("")}</div>
  <div class="review-text"><b>Help recognize</b><span>3 faces to check</span></div><button class="pill-btn">Review</button></div>`;
lib.querySelector(".row").insertAdjacentHTML("afterend", review);

const cover = (n, name, count, w, zoom) => `<div class="place" style="background:linear-gradient(transparent 30%%, rgba(0,0,0,.7)), ${pic(n, w, 115, zoom, .4)}"><b>${name}</b><span>${count}</span></div>`;
lib.querySelector("#albums").innerHTML = [["rontgen", "Camera", "1,412"], ["tesla", "Lab", "214"], ["verne", "Travel", "96"], ["socrates", "Friends", "58"]]
  .map(([n, name, c]) => `<div><div class="cov" style="background:${pic(n, 112, 112, 1.35, .45)}"></div><div><b>${name}</b><span>${c}</span></div></div>`).join("") + arrow;
lib.querySelector("#places").innerHTML = [["aurelius", "Rome", "128"], ["socrates", "Athens", "96"], ["darwin", "Cambridge", "74"]]
  .map(([n, name, c]) => cover(n, name, c, 153, 1.05)).join("") + arrow;
lib.querySelector("#library-categories").innerHTML = [["schrodinger_cat", "Pets", "412"], ["nietzsche", "Selfies", "96"], ["tesla", "Night", "44"], ["socrates", "Group photos", "71"]]
  .map(([n, name, c]) => cover(n, name, c, 96, 1.2)).join("") + arrow;
// #tall: the whole list in one tall phone. A scrolled list leaves tiles unpainted in headless Brave.
const st = lib.querySelector(".status").offsetHeight, h = st + scroll.scrollHeight;
if (location.hash == "#tall") lib.style.height = h + "px";
window.tall = [h, st];
"""


def shoot(page: Path, tmp: Path, tall: bool) -> tuple[bytes, int, int]:
    """Open [page] in headless Brave over the DevTools port.

    Returns a PNG at 3x (the whole list if [tall], else the top 800 dp) with the list's height and the status bar's height in dp.
    Brave's --screenshot flag hangs without a display, so this drives it over CDP instead.
    """
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        port = s.getsockname()[1]
    brave = subprocess.Popen([BRAVE, "--headless=new", "--disable-gpu", f"--user-data-dir={tmp}/brave",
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

            cdp("Emulation.setDeviceMetricsOverride", width=360, height=800, deviceScaleFactor=3, mobile=False)
            cdp("Page.navigate", url=f"file://{page}" + ("#tall" if tall else ""))
            time.sleep(4)  # the page, its fonts and the 1254 px portraits
            h, st = json.loads(cdp("Runtime.evaluate", expression="JSON.stringify(window.tall)")["result"]["value"])
            if tall:
                cdp("Emulation.setDeviceMetricsOverride", width=360, height=h, deviceScaleFactor=3, mobile=False)
            cdp("Runtime.evaluate", expression="document.fonts.ready.then(() => 1)", awaitPromise=True)
            png = None
            for _ in range(8):  # a capture right after the load can miss text: take it again until two in a row match
                time.sleep(1)
                last, png = png, base64.b64decode(cdp("Page.captureScreenshot", format="png")["data"])
                if png == last:
                    break
            return png, h, st
    finally:
        brave.terminate()


def save(img: Image.Image, name: str) -> None:
    img = img.resize((720, 1600), Image.LANCZOS)
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, 719, 1599), radius=84, fill=255)  # 42 dp, like the old picture
    img.putalpha(mask)
    img.save(ROOT / f"docs/img/library-{name}.png", optimize=True)


def main(tmp: Path) -> None:
    html = (ROOT / "docs/design.html").read_text()
    html = "\n".join(l for l in html.split("\n") if "fonts.googleapis.com" not in l)
    js = "{" + JS % {"ai": AI} + "}"  # a block: the mockup's scripts already own `face` and `people`
    page = tmp / "library.html"
    page.write_text(html.replace("</head>", f"<style>{CSS}</style></head>").replace("</body>", f"<script>{js}</script></body>"))
    save(Image.open(io.BytesIO(shoot(page, tmp, False)[0])).convert("RGBA"), "top")
    png, h, st = shoot(page, tmp, True)
    img = Image.open(io.BytesIO(png)).convert("RGBA")
    assert img.size == (1080, 3 * h), img.size
    bottom = img.crop((0, 3 * (h - 800), 1080, 3 * h))  # the list scrolled to its end, under the same status bar
    bottom.paste(img.crop((0, 0, 1080, 3 * st)), (0, 0))
    save(bottom, "bottom")


if __name__ == "__main__":
    with tempfile.TemporaryDirectory() as t:
        main(Path(t))
