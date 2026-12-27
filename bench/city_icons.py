"""Landmark icons for Details: one file per town, app/src/main/assets/cities/<GeoNames id>, each line one filled path on 120 x 120.

uv run bench/city_icons.py   (after a new towns.tsv, or a new COMMIT)
Icons and coordinates: City Icons by Studio Partdirector (https://svgcities.com), CC BY 4.0. Downloaded into testdata/city-icons/.
"""

import json
import re
import shutil
import tarfile
import unicodedata
import urllib.request
from pathlib import Path

from places import app_towns, km

COMMIT = "feb7d73c995555b94bc7dbe3cecf4205f245e61f"
SRC = Path("testdata/city-icons")
OUT = Path("app/src/main/assets/cities")
MAX_KM = 10  # farther, the photo's town is another place (Meroe's pyramids are 43 km from the nearest town)


def plain(s):
    return re.sub("[^a-z]", "", unicodedata.normalize("NFD", s.lower()))


def main():
    root = SRC / f"city-icons-{COMMIT}"
    if not root.exists():
        SRC.mkdir(parents=True, exist_ok=True)
        tar, _ = urllib.request.urlretrieve(f"https://codeload.github.com/anto1/city-icons/tar.gz/{COMMIT}")
        with tarfile.open(tar) as t:
            t.extractall(SRC, filter="data")
    ids, names, lats, lons = app_towns()
    coords = json.loads((root / "src/data/coordinates.json").read_text())["coords"]
    icons = [i for f in sorted((root / "src/data/icons").glob("*.json")) for i in json.loads(f.read_text())]
    towns = {}  # id -> (sort key, paths)
    for icon in icons:
        file = icon["svgFilename"]
        d = km(*coords[icon["_id"]], lats, lons)
        i = d.argmin()  # the app's own rule, so a photo taken there has this town
        svg = re.sub(r"<defs>.*?</defs>", "", (root / "public/icons" / file).read_text(), flags=re.S)
        if d[i] > MAX_KM or "stroke=" in svg:  # 1 town has an icon with a stroke only: not worth a second kind of path
            print(f"skipped {file}: {names[i]}, {d[i]:.0f} km{', has strokes' if 'stroke=' in svg else ''}")
            continue
        # several icons for one town: the town's own name first, then the shortest file name (the plain one)
        best = ((plain(icon["city"]) != plain(names[i]), len(file), file), re.findall(r'\sd="([^"]+)"', svg))
        towns[ids[i]] = min(towns.get(ids[i], best), best)
    shutil.rmtree(OUT, ignore_errors=True)
    OUT.mkdir(parents=True)
    for town, (_, paths) in towns.items():
        (OUT / str(town)).write_text("\n".join(paths) + "\n")
    print(f"wrote {len(towns)} towns, {sum(f.stat().st_size for f in OUT.iterdir()) / 1e6:.1f} MB")


if __name__ == "__main__":
    main()
