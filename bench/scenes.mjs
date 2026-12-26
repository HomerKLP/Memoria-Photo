// Places scenes: draws a city from its tags. The plan is in ROADMAP.md (Places redesign); this code is the reference for the Kotlin version.
//   node bench/scenes.mjs              -> testdata/out/scenes.html, every tagged city by day and by night, to check by eye
//   node bench/scenes.mjs svg 2988507  -> one scene as SVG, for docs/design.html
// A scene is 360 x 240 with the ground at the bottom. The town's GeoNames id is the seed, so a town always gets the same scene.
import { writeFileSync } from "node:fs";

const pts = a => "M" + a.map(p => p.map(n => +n.toFixed(1)).join(" ")).join("L") + "Z";
const shape = (d, v, more = "") => `<path d="${Array.isArray(d) ? pts(d) : d}" fill="var(--${v})" ${more}/>`;
const at = (x, y, s, inner) => `<g transform="translate(${x} ${y}) scale(${s})">${inner}</g>`;
const mirror = side => [...side.map(([w, h]) => [-w, -h]), ...side.slice().reverse().map(([w, h]) => [w, -h])]; // half widths by height, from the ground up
const stars = `<g class="stars" fill="#fff">${[[216, 34], [248, 52], [300, 20], [338, 60], [322, 34], [18, 92], [182, 84], [66, 78], [262, 12], [102, 96], [206, 66], [280, 98], [350, 14], [134, 72], [40, 118], [232, 8], [312, 82], [6, 66]]
  .map(([x, y], i) => i % 4 ? `<circle cx="${x}" cy="${y}" r="${i % 3 ? .8 : 1.3}"/>` : `<path d="M${x} ${y - 4}l1 3 3 1-3 1-1 3-1-3-3-1 3-1z"/>`).join("")}</g>`;
// The sun by day; at night a crescent moon in its place. CSS shows one of them.
const sun = (x, y, r) => {
  const m = Math.min(r, 16), px = (x + m * .34).toFixed(1), py = (y - m * .94).toFixed(1), qx = (x + m * .94).toFixed(1), qy = (y + m * .34).toFixed(1);
  return `<g class="sun"><circle cx="${x}" cy="${y}" r="${r * 1.7}" fill="var(--sun)" opacity=".25"/><circle cx="${x}" cy="${y}" r="${r}" fill="var(--sun)"/></g>`
    + `<g class="moon" fill="#F6EACB"><circle cx="${x}" cy="${y}" r="${m * 2}" opacity=".08"/><path d="M${px} ${py}A${m} ${m} 0 1 0 ${qx} ${qy}A${m * .8} ${m * .8} 0 0 1 ${px} ${py}Z"/></g>`;
};
// The nearest layer: in a scene's hero it has the page's color, so the drawing runs into the photos.
const ground = `<path d="M0 222C60 206 120 212 180 220S300 232 360 214V241H0Z" fill="var(--front)"/>`;

// Eiffel Tower: 324 m drawn 174 high; the legs follow the real curve closely enough.
const eiffelW = h => 33 * Math.exp(-h / 51) + .8;
const hs = (a, b, n = 12) => Array.from({ length: n + 1 }, (_, i) => a + (b - a) * i / n);
const eiffel = () => {
  const out = mirror([...hs(0, 158).map(h => [eiffelW(h), h]), [.7, 160], [.6, 174]]);
  const arch = [...Array.from({ length: 13 }, (_, i) => [-19 * Math.cos(Math.PI * i / 12), -23 * Math.sin(Math.PI * i / 12)])];
  const hole = (a, b, t) => mirror(hs(a, b, 4).map(h => [Math.max(.2, eiffelW(h) - t), h]));
  const cross = [[36, 57], [66, 80], [80, 94], [94, 108], [108, 122]].map(([a, b]) => `M${-eiffelW(a)} ${-a}L${eiffelW(b)} ${-b}M${eiffelW(a)} ${-a}L${-eiffelW(b)} ${-b}`).join("");
  return `<path fill-rule="evenodd" d="${pts(out)}${pts(arch)}${pts(hole(36, 56, 6))}${pts(hole(66, 92, 4))}" fill="var(--tw)"/><path d="${cross}" stroke="var(--tw)" stroke-width="1"/>`
    + [[29, 21.5, 5], [59, 12.5, 4], [146, 4, 3]].map(([h, w, t]) => `<rect x="${-w}" y="${-h - t}" width="${w * 2}" height="${t}" fill="var(--tw)"/>`).join("")
    + `<path d="M-21 -31.5H21M-12 -61H12" stroke="var(--hs)" stroke-width="1"/>`;
};
const puff = (x, y, r, v) => `<g fill="var(--${v})"><circle cx="${x}" cy="${y}" r="${r}"/><circle cx="${x - r * .8}" cy="${y + r * .5}" r="${r * .75}"/><circle cx="${x + r * .8}" cy="${y + r * .5}" r="${r * .8}"/><rect x="${x - 1.5}" y="${y}" width="3" height="${r * 2.6}"/></g>`;

// Snow peak: a lit side, a shaded side, and a ragged snow line
const peak = (x, y, w, s) => {
  const h = 200 - y, p = (dx, dy) => [x + w * dx, y + h * dy];
  return shape([p(0, 0), p(-.3, .36), p(-.42, .42), p(-1, 1), p(1, 1), p(.52, .5), p(.38, .43)], "l1")
    + shape([p(0, 0), p(.38, .43), p(.52, .5), p(1, 1), p(.1, 1), p(.2, .6), p(.02, .32)], "l2")
    + shape([p(0, 0), p(-.3 * s / .36, s), p(-.17, s * .82), p(-.11, s * 1.2), p(-.02, s * .9), p(.05, s * 1.35), p(.13, s * .95), p(.22, s * 1.12), p(.38 * s / .43, s)], "hi")
    + shape([p(0, 0), p(.38 * s / .43, s), p(.22, s * 1.12), p(.13, s * .95), p(.05, s * 1.35), p(.02, s * .8)], "hs");
};
const spruce = (x, y, h, v) => shape(mirror([[1.2, 0], [1.2, .1], [6, .1], [3.4, .36], [4.8, .36], [2.6, .6], [3.6, .6], [1.6, .82], [2, .82], [.1, 1]].map(([w, k]) => [w * h / 34, k * h])).map(([a, b]) => [x + a, y + b]), v);

// Wat Arun's prang: stepped base, ribbed tower, thin crown
const prangSide = [[34, 0], [34, 8], [29, 8], [27, 20], [23, 20], [21, 33], [17, 33], [15, 46], [11.5, 46], [11, 70], [9.4, 92], [6.6, 108], [3.4, 117], [1.3, 121], [1.1, 130], [0, 142]];
const prang = (v = "l3") => shape(mirror(prangSide), v)
  + [[8, 29], [20, 23], [33, 17], [46, 11.5], [56, 11], [66, 11], [76, 10.4], [86, 9.6], [96, 8.4], [105, 6.8]].map(([h, w]) => `<path d="M${-w} ${-h}H${w}" stroke="var(--hs)" stroke-width="1.6"/>`).join("")
  + `<path d="M-3.5 -46v-9a3.5 4.5 0 0 1 7 0v9zM-4 -20v-7a4 5 0 0 1 8 0v7z" fill="var(--hi)"/>`;
// Thai hall: three stacked gables with curled ends
const wat = (v, w) => [[0, 1, 0], [15, .74, 0], [28, .48, 0]].map(([h, k]) => shape(`M${-44 * k} ${-24 - h}q${24 * k} ${-2} ${44 * k} ${-24}q${20 * k} ${22} ${44 * k} ${24}l3 -5l-1 9H${-44 * k - 2}l-1 -9z`, v) + `<path d="M${-36 * k} ${-25 - h}q${20 * k} -2 ${36 * k} -18q${16 * k} 16 ${36 * k} 18" fill="none" stroke="var(--hs)" stroke-width="1.6"/>`).join("")
  + shape("M0 -74q-3 -8 1 -14q0 8 2 14z", v) + shape([[-34, 0], [-34, -22], [34, -22], [34, 0]], v) + [-26, -13, 0, 13, 26].map(x => `<rect x="${x - 2.5}" y="-17" width="5" height="17" fill="var(--hi)" opacity=".8"/>`).join("");
const palm = (x, y, h, v, lean = 8) => `<path d="M${x} ${y}q${-lean * .2} ${-h * .6} ${lean} ${-h}" fill="none" stroke="var(--${v})" stroke-width="3.4" stroke-linecap="round"/>`
  + at(x + lean, y - h, h / 70, [[-34, 8], [-30, -12], [-14, -24], [12, -24], [30, -12], [35, 8], [-18, 22], [19, 22]].map(([a, b]) => shape(`M0 0Q${a * .5} ${b * .5 - 14} ${a} ${b}Q${a * .5} ${b * .5 - 4} 0 0Z`, v)).join(""));

// Scenes built from tags: "color back town landmark landmark ground boat trees". A tag only fills its own layer and never picks a position:
// sky, back, town (pale), second landmark (pale), main landmark (the strongest color), ground, boat, trees at the edges.
const layers = {
  color: { alpine: "almaty", rose: "paris", sunset: "bangkok", haze: "tokyo", mild: "mild", cold: "cold", dry: "dry", warm: "warm",
    coral: "losangeles", dusk: "istanbul", harbor: "newyork", breeze: "wellington", steppe: "semey", slate: "minsk", peach: "milan" }, // the .w-* class
  back: { snow_peaks: 1, volcano: 1, hills: 1 },
  town: { skyline: 1, old_town: 1, roofs: 1, blocks: 1, village: 1 },
  ground: { street: 208, river: 198, sea: 198, beach: 190 }, // where the town stands
  boat: { ferry: 1, longtail: 1, sailboat: 1 },
  trees: { palms: 1, spruces: 1, cherry: 1, poplars: 1, trees: 1 },
};
const rect = (x, y, w, h, v, more = "") => `<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="var(--${v})" ${more}/>`;
const line = (d, v, w = 1.4, more = "") => `<path d="${d}" fill="none" stroke="var(--${v})" stroke-width="${w}" stroke-linecap="round" ${more}/>`;
// One drawing per landmark: it stands on 0, 0 and grows up. [w] half its width, [h] its height, [color] only if everyone knows it.
const landmarks = {
  eiffel_tower: { w: 36, h: 174, draw: eiffel },
  sacre_coeur: { w: 24, h: 60, draw: () => at(0, -12, 1.2, shape("M-20 10V-12H20V10ZM-7 -12C-9 -26 -4 -33 0 -40C4 -33 9 -26 7 -12ZM-17 -12C-18 -20 -15 -23 -13 -27C-11 -23 -8 -20 -9 -12ZM9 -12C8 -20 11 -23 13 -27C15 -23 18 -20 17 -12Z", "tw")) },
  wat_arun: { w: 56, h: 142, draw: () => at(-42, 0, .42, prang("tw")) + at(42, 0, .42, prang("tw")) + prang("tw") },
  thai_hall: { w: 44, h: 88, draw: () => wat("tw") },
  duomo: { w: 60, h: 138, draw: () => {
    const spike = (x, y, h) => shape([[x - 2.6, y], [x, y - h], [x + 2.6, y]], "tw") + `<circle cx="${x}" cy="${y - h}" r="1.1" fill="var(--hi)"/>`;
    return shape([[-9, -60], [-4, -108], [0, -136], [4, -108], [9, -60]], "tw") + `<circle cy="-137" r="2" fill="var(--hi)"/>` + [[14, 100], [24, 92]].map(([x, h]) => spike(-x, -58, h - 58) + spike(x, -58, h - 58)).join("")
      + shape(mirror([[58, 0], [58, 44], [38, 58], [18, 72], [0, 82]]), "tw") + [[58, 44], [38, 58], [18, 72]].map(([x, h]) => [-x, x].map(a => rect(a - 3, -h - 4, 6, h + 4, "tw") + spike(a, -h - 4, 18) + line(`M${a} -2V${-h}`, "hs", 1.2)).join("")).join("")
      + line("M-58 -44L-38 -58L-18 -72L0 -82L18 -72L38 -58L58 -44", "hs", 1.6) + [[-48, 13], [-28, 16], [0, 22], [28, 16], [48, 13]].map(([x, h]) => shape(`M${x - 5} 0V${-h}Q${x} ${-h - 8} ${x + 5} ${-h}V0Z`, "l5")).join("")
      + [[-28, 36], [0, 44], [28, 36]].map(([x, y]) => shape(`M${x - 4} ${-y + 8}V${-y - 4}Q${x} ${-y - 11} ${x + 4} ${-y - 4}V${-y + 8}Z`, "hi")).join("");
  } },
  hollywood_sign: { w: 60, h: 62, far: true, draw: () => at(0, -8, 1, shape("M-250 10C-190 -30 -120 -34 -70 -36S-20 -66 30 -64S110 -36 150 -44V60H-250Z", "l2") + shape("M-250 24C-150 -6 -80 -10 -20 -22S80 -30 150 -8V60H-250Z", "l3", 'opacity=".55"') + [-42, -25, -8, 9, 26, 42].map(x => line(`M${x} -38V-30`, "l4", 1.2)).join("") + `<text y="-38" text-anchor="middle" font-weight="700" font-size="14" letter-spacing="1" fill="#fff">HOLLYWOOD</text>`) },
  kok_tobe: { w: 40, h: 110, far: true, draw: () => shape("M-250 0C-200 -20 -160 -8 -110 -14S-40 -46 6 -48S80 -30 140 -22V60H-250Z", "l3") + at(4, -46, 1.25, `<path d="M-1.8 0L-.8 -44H.8L1.8 0ZM-4.5 -23H4.5L3.4 -16H-3.4ZM-.4 -44h.8v-14h-.8z" fill="var(--tw)"/>`) },
  city_gates: { w: 66, h: 116, draw: () => {
    const tower = (x, mark) => at(x, 0, 1, rect(-19, -80, 38, 80, "tw") + rect(-14, -96, 28, 17, "tw") + rect(-9, -106, 18, 11, "tw") + shape([[-9, -106], [0, -116], [9, -106]], "tw") + [-17, 17].map(a => shape([[a - 2, -80], [a, -90], [a + 2, -80]], "tw")).join("")
      + line("M-19 -80H19M-14 -96H14M-19 -20H19", "hs", 1.6) + [-13, -4.5, 4, 12].map(a => [72, 60, 48, 36, 14].map((y, i) => rect(a - 1.5, -y, 3.4, 6.5, "hi", `rx=".6" opacity="${(i * 3 + Math.round(a)) % 4 ? .85 : .3}"`)).join("")).join("") + mark);
    return [-1, 1].map(s => rect(s < 0 ? -72 : 52, -42, 20, 42, "tw") + line(`M${s * 53} -42H${s * 71}`, "hs", 1.6)).join("") + tower(-33, `<circle cy="-88" r="6" fill="var(--hi)"/>` + line("M0 -88V-92M0 -88H2.800", "l5", 1.2)) + tower(33, `<circle cy="-88" r="4.500" fill="var(--hs)"/>`);
  } },
  national_library: { w: 32, h: 80, draw: () => rect(-26, -10, 52, 10, "tw") + at(0, -44, 1, shape([[-14, -34], [14, -34], [32, -14], [32, 12], [14, 34], [-14, 34], [-32, 12], [-32, -14]], "tw") + shape([[-14, -34], [14, -34], [10, -12], [-10, -12]], "hs") + shape([[-10, -12], [10, -12], [10, 12], [-10, 12]], "hi", 'opacity=".7"') + line("M-14 -34L-10 -12L-32 -14M14 -34L10 -12L32 -14M-14 34L-10 12L-32 12M14 34L10 12L32 12M-10 -12V12M10 -12V12M-10 12H10", "hs", 1.2)) },
  blue_mosque: { w: 70, h: 136, draw: () => {
    const minaret = (x, h) => shape([[x - 3.2, 0], [x - 2.4, -h], [x + 2.4, -h], [x + 3.2, 0]], "tw") + line([.46, .68].map(k => `M${x - 4} ${-h * k}h8`).join(""), "hs") + shape([[x - 3.2, -h], [x, -h - 14], [x + 3.2, -h]], "tw");
    const dome = (x, y, r, h) => shape(`M${x - r} ${y}C${x - r} ${y - h * .55} ${x - r * .62} ${y - h} ${x} ${y - h}C${x + r * .62} ${y - h} ${x + r} ${y - h * .55} ${x + r} ${y}Z`, "tw") + line(`M${x} ${y - h}v-7`, "hi") + line(`M${x - r} ${y}H${x + r}`, "hs");
    return minaret(-66, 108) + minaret(-46, 122) + minaret(46, 122) + minaret(66, 108) + rect(-60, -16, 120, 16, "tw") + rect(-48, -38, 96, 38, "tw") + rect(-38, -48, 76, 11, "tw") + dome(0, -48, 40, 34) + dome(-38, -24, 20, 14) + dome(38, -24, 20, 14)
      + [-34, -20, 20, 34].map(x => shape(`M${x - 3} -8V-18Q${x} -24 ${x + 3} -18V-8Z`, "hi")).join("") + shape("M-7 0V-14Q0 -24 7 -14V0Z", "l5");
  } },
  galata_tower: { w: 14, h: 78, draw: () => shape([[-10, 0], [-8, -34], [-10, -36], [-10, -52], [10, -52], [10, -36], [8, -34], [10, 0]], "tw") + shape([[-11, -52], [0, -78], [11, -52]], "l4") + [-5, 0, 5].map(x => rect(x - 1.2, -48, 2.4, 7, "hi")).join("") + line("M-10 -36H10", "hs") },
  tokyo_tower: { w: 30, h: 180, color: "#DE5648", draw: () => {
    const side = [[23, 0], [18, 22], [13, 48], [9, 78], [6.5, 104], [4.6, 124], [2.6, 140], [1.4, 152], [1, 180]];
    return `<path fill-rule="evenodd" d="${pts(mirror(side))}${pts(mirror([[14, 0], [12, 16], [8, 34]]))}" fill="var(--tw)"/>` + `<path d="M-13 -48L9 -78M13 -48L-9 -78M-9 -78L6.500 -104M9 -78L-6.500 -104M-6.500 -104L4.600 -124M6.500 -104L-4.600 -124M-9 -78H9M-6.500 -104H6.500" stroke="#FFF0D8" stroke-width="1" opacity=".6"/>`
      + rect(-15, -68, 30, 9, "tw", 'rx="1.5"') + rect(-7.5, -129, 15, 7, "tw", 'rx="1.2"') + `<path d="M-13 -63.500H13M-6 -125.500H6" stroke="#FFF0D8" stroke-width="3"/>`;
  } },
  statue_of_liberty: { w: 30, h: 122, color: "#6FA997", draw: () => shape("M-44 2Q0 -12 44 2Z", "l5") + at(0, -36, 1.2, shape([[-16, 30], [-12, 12], [12, 12], [16, 30]], "l4") + shape([[-9, 12], [-7, -3], [7, -3], [9, 12]], "l3")
    + shape([[-9, -3], [-7, -22], [-8, -38], [-5, -52], [0, -56], [5, -52], [8, -38], [7, -22], [9, -3]], "tw") + line("M-5 -6C-4 -20 -2 -34 3 -46M2 -5C3 -16 4 -24 4 -32", "l4", 1.2, 'opacity=".5"') + `<circle cy="-60" r="5" fill="var(--tw)"/>` + line("M-5 -63L-9 -70M-2.500 -65L-4 -73M0 -65V-74M2.500 -65L4 -73M5 -63L9 -70", "tw", 1.5)
    + line("M6 -48L12 -62L13 -72", "tw", 3.6) + shape("M10 -73h6l1 -3h-8z", "tw") + `<path d="M13 -86q5 6 0 10q-5 -4 0 -10z" fill="#FFC861"/>` + line("M-6 -46L-11 -38", "tw", 3.6) + `<rect x="-16" y="-46" width="8" height="12" rx="1" fill="var(--tw)" transform="rotate(-12 -12 -40)"/>`) },
  empire_state: { w: 16, h: 156, draw: () => shape(mirror([[15, 0], [15, 22], [11, 26], [11, 40], [8, 44], [8, 84], [6, 88], [5, 104], [2, 110], [2, 126], [.8, 130], [.8, 156]]), "tw") + [-5, 0, 5].map(x => line(`M${x} -8V-80`, "hi", 1.4, 'stroke-dasharray="4 5" stroke-linecap="butt" opacity=".7"')).join("") },
  beehive: { w: 60, h: 104, draw: () => rect(-62, -15, 124, 15, "tw") + line("M-56 -7H56", "hi", 3, 'stroke-dasharray="4 4" stroke-linecap="butt" opacity=".7"') + shape(mirror([[34, 14], [41, 20], [41, 40], [38, 54], [32, 66], [23, 74], [15, 77], [15, 84], [5, 86], [5, 90], [.8, 90], [.8, 106]]), "tw")
    + [[23, 38], [32, 38], [41, 37], [50, 35], [59, 31], [67, 25]].map(([y, w]) => `<path d="M${-w} ${-y}Q0 ${-y + 5} ${w} ${-y}" fill="none" stroke="var(--hi)" stroke-width="4" stroke-dasharray="2.600 2.200" opacity=".75"/>`).join("") },
  funicular: { w: 50, h: 62, draw: () => shape("M-58 2C-30 -6 10 -40 32 -56Q48 -60 60 2Z", "l3") + line("M-46 -4L30 -52", "hs", 2.4) + `<g transform="translate(-6 -30) rotate(-32)"><rect x="-14" y="-13" width="28" height="12" rx="2.500" fill="#C9564E"/><path d="M-10 -8H10" stroke="#FFE9B2" stroke-width="4.500" stroke-dasharray="5 2.500"/></g>` },
  suspension_bridge: { wide: true, h: 104, draw: () => {
    const [a, b, top, deck] = [92, 264, 100, 14], mid = (a + b) / 2, half = (b - a) / 2;
    const cable = x => x < a ? deck + (top - deck) * (x + 60) ** 2 / (a + 60) ** 2 : x > b ? deck + (top - deck) * (420 - x) ** 2 / (420 - b) ** 2 : 24 + (top - 24) * ((x - mid) / half) ** 2;
    const xs = Array.from({ length: 61 }, (_, i) => i * 6);
    return line("M" + xs.map(x => `${x} ${-cable(x).toFixed(1)}`).join("L"), "tw", 2.4) + xs.filter((x, i) => i % 2 && Math.abs(x - a) > 5 && Math.abs(x - b) > 5).map(x => line(`M${x} ${-cable(x).toFixed(1)}V${-deck}`, "tw", 1, 'opacity=".7"')).join("")
      + [a, b].map(x => shape([[x - 6, 8], [x - 4, -top - 4], [x + 4, -top - 4], [x + 6, 8]], "tw") + line(`M${x - 5} ${-top + 14}H${x + 5}M${x - 5} -54H${x + 5}`, "hs", 1.6)).join("") + rect(0, -deck - 1, 360, 5, "tw") + line(`M0 ${-deck - 1}H360`, "hs", 1);
  } },
};
const readTags = text => {
  const tags = text.split(" "), out = { marks: tags.filter(t => landmarks[t]) };
  for (const t of tags) if (!landmarks[t] && !Object.values(layers).some(l => l[t])) throw new Error(`Unknown scene tag: ${t}`);
  for (const l in layers) out[l] = tags.find(t => layers[l][t]);
  out.ground ??= "street";
  if (out.marks.some(m => landmarks[m].wide) && out.ground === "street") out.ground = "river"; // a bridge needs water
  if (out.ground === "street") out.boat = undefined; // a boat too
  if (out.back === "snow_peaks" && out.trees === "palms") out.trees = "spruces"; // no palms in the snow
  return out;
};
const tagArt = (id, text) => {
  const t = readTags(text), base = layers.ground[t.ground], [main, second] = t.marks.map(m => landmarks[m]), water = t.ground !== "street";
  let n = id % 233280;
  const r = (a = 0, b = 1) => a + (b - a) * ((n = (n * 9301 + 49297) % 233280) / 233280);
  r(); r();
  const pick = a => a[Math.floor(r(0, a.length))];
  // Left or right: a tall landmark stays right, clear of the name. Both places are inside the part a small card shows (58 to 302).
  const left = !!main && !main.wide && !main.far && main.h < 118 && r() < .5, X = (left ? 124 : 234) + r(-6, 6), X2 = (left ? 252 : 110) + r(-6, 6);
  const k1 = main ? Math.min(1, 158 / main.h) : 1, k2 = second ? Math.min(1, 104 / second.h) : 1;
  const free = [main && !main.wide && !main.far && [X, main.w * k1 + 5], second && [X2, second.w * k2 + 4]].filter(Boolean);
  const isFree = (x, e) => !free.some(([c, half]) => e > c - half && x < c + half);
  const tall = t.back === "volcano" || t.back === "snow_peaks" ? .55 : 1; // peaks stay above the houses

  // Windows in a clean grid, most of them lit
  const windows = (x, y, w, h, dx = 8, dy = 11, lit = "win") => {
    const cols = Math.max(1, Math.floor((w - 5) / dx)), pad = (w - (cols - 1) * dx - 3.5) / 2;
    return Array.from({ length: Math.max(0, Math.floor((h - 6) / dy)) }, (_, j) => Array.from({ length: cols }, (_, i) => rect((x + pad + i * dx).toFixed(1), (y + 7 + j * dy).toFixed(1), 3.5, 5.5, lit, `rx=".6" opacity="${r() < .68 ? .85 : .25}"`)).join("")).join("");
  };
  // Downtown: towers rise to one peak, so the skyline has a shape
  const downtown = (cx, up, half) => Array.from({ length: 9 }, (_, i) => {
    const w = r(16, 25), x = cx - half + i * half / 4 - w / 2, h = up * (.36 + .64 * Math.exp(-(((x + w / 2 - cx) / half) ** 2) * 2.4)) * r(.78, 1), y = base - h, e = x + w, m = x + w / 2;
    const top = pick([[[x, y], [e, y]], [[x, y + 10], [e, y - 4]], [[x, y], [x + w * .25, y], [x + w * .25, y - 8], [x + w * .75, y - 8], [x + w * .75, y], [e, y]], [[x, y], [m, y - 13], [e, y]], [[x, y], [m - 1, y], [m, y - 22], [m + 1, y], [e, y]]]);
    return { h, x, e, svg: shape([[x, 240], ...top, [e, 240]], i % 2 ? "l3" : "l2") + windows(x, y + 2, w, h - 4, 8, 11, "hi") };
  }).filter(b => isFree(b.x, b.e)).sort((a, b) => b.h - a.h).map(b => b.svg).join("");
  // Far roofs: one pale line behind everything
  const far = (lo, hi) => {
    const v = t.back === "hills" ? "r2" : "l1";
    let out = "", x = -r(0, 14);
    for (let e; x < 360; x = e + r(0, 4)) {
      const w = r(16, 32), y = base - r(lo, hi) * (main?.far && x > 150 && x < 310 ? .3 : 1);
      e = x + w;
      out += shape([[x, 240], [x, y], ...(t.town === "skyline" || t.town === "blocks" ? [] : [[x + w / 2, y - w * .32]]), [e, y], [e, 240]], v);
    }
    return out + shape(`M0 ${base - 14}H360V240H0Z`, v);
  };
  // Houses in front: dark and detailed, each town style has its own
  const houses = {
    old_town: (x, w, h, v) => { const y = base - h; return shape([[x, 240], [x, y], [x + 4, y - 14], [x + w - 4, y - 14], [x + w, y], [x + w, 240]], v) + `<path d="M${x + 7} ${y - 13}v-9h6v9zM${x + w - 14} ${y - 13}v-11h5v11z" fill="var(--${v})"/>` + rect(x + w * .3 - 2, y - 9, 4, 6, "win", 'opacity=".8"') + rect(x + w * .7 - 2, y - 9, 4, 6, "win", 'opacity=".4"') + windows(x, y, w, h, 11, 12); },
    roofs: (x, w, h, v) => { const y = base - h; return shape([[x, 240], [x, y], [x + w, y], [x + w, 240]], v) + shape([[x - 3, y + 1], [x + 7, y - 11], [x + w - 7, y - 11], [x + w + 3, y + 1]], "l5", 'opacity=".75"') + rect(x + w * .65, y - 17, 5, 8, "l5", 'opacity=".75"') + windows(x, y, w, h, 12, 12); },
    blocks: (x, w, h, v) => { const y = base - h; return shape([[x, 240], [x, y], [x + w, y], [x + w, 240]], v) + rect(x + w * .3, y - 5, w * .3, 6, v) + (r() < .4 ? line(`M${x + w * .75} ${y}v-14`, v, 1.4) : "") + windows(x, y, w, h, 8, 9); },
    village: (x, w, h, v) => { const y = base - h, snow = t.back === "snow_peaks"; return shape([[x, 240], [x, y], [x + w / 2, y - w * .42], [x + w, y], [x + w, 240]], v) + rect(x + w * .7, y - w * .34, 5, 12, v) + `<path d="M${x - 4} ${y + 3}L${x + w / 2} ${y - w * .44}L${x + w + 4} ${y + 3}" fill="none" stroke="${snow ? "#F4F8FB" : "var(--l5)"}" stroke-width="4" stroke-linejoin="round" stroke-linecap="round"/>` + windows(x, y, w, h, 11, 11); },
  };
  houses.skyline = houses.blocks;
  const size = { old_town: [36, 50, 30, 46], roofs: [32, 48, 20, 34], blocks: [28, 42, 24, 50], village: [26, 34, 14, 22], skyline: [24, 34, 16, 30] }[t.town];
  const front = () => {
    let out = "", x = -r(4, 24), i = Math.floor(r(0, 2));
    for (let e; x < 360; x = e + (t.town === "village" ? r(10, 26) : r(0, 5)), i++) {
      const w = r(size[0], size[1]), h = r(size[2], size[3]) * (main?.far && x > 190 && x < 300 ? .55 : 1);
      e = x + w;
      if (isFree(x + 3, e - 3) && !(t.town === "skyline" && r() < .3)) out += houses[t.town](Math.round(x), Math.round(w), Math.round(h), i % 2 ? "h1" : "h2");
    }
    return out;
  };

  const peakX = left ? [[-10, 100, 90, .32], [236, 72, 118, .4], [350, 100, 92, .34]] : [[30, 112, 84, .3], [126, 72, 116, .4], [318, 86, 104, .36]]; // the valley is behind the landmark
  const back = { snow_peaks: () => `<g style="--hi:color-mix(in srgb, #fff 90%, var(--l1));--hs:color-mix(in srgb, #fff 62%, var(--l2))">${peakX.map(a => peak(...a)).join("")}</g>`,
    volcano: () => at(left ? 70 : -54, 0, 1, shape("M-24 204Q100 168 148 126Q162 110 172 88H188Q198 110 212 126Q260 168 384 204Z", "l1") + shape("M170 88H190Q198 108 212 126Q260 168 384 204H240Q214 160 200 130Q186 104 170 88Z", "l2", 'opacity=".4"') + shape("M155 114Q164 99 172 88H188Q196 99 205 114L193 108L184 118L176 110L165 117Z", "l1", 'style="fill:color-mix(in srgb, #fff 86%, var(--l1))"')),
    hills: () => { const a = r(-12, 12); return shape(`M0 ${152 + a}C60 ${112 + a} 120 ${124 - a} 180 ${148 - a}S300 ${114 + a} 360 ${134 + a}V240H0Z`, "l1"); } }[t.back]?.() ?? "";
  const big = t.color === "sunset" || t.color === "coral" || t.color === "dusk", high = tall < 1; // a low sun is big, over mountains it is small and high
  const [sx, sy, sr] = high ? [left ? 150 : 274, 72, 13] : [left ? 200 : 150 + r(-14, 14), big ? 118 : 96 + r(-4, 8), big ? r(30, 38) : r(17, 23)];
  const sky = r() < .5 ? line(left ? "M286 84q4 -4 8 0M298 78q4 -4 8 0M306 90q3 -3 6 0" : "M44 108q4 -4 8 0M56 102q4 -4 8 0M66 114q3 -3 6 0", "l4", 1.4)
    : [[left ? 262 : high ? 336 : 286, high ? 104 : 88, 1], [left ? 306 : 30, 112, .7]].map(([x, y, k]) => at(x, y, k, `<path d="M-22 6a6 6 0 0 1 4 -11a10 10 0 0 1 18 -3a8 8 0 0 1 14 5a5 5 0 0 1 4 9z" fill="var(--s2)" opacity=".55"/>`)).join("");
  const paint = (m, x, k) => `<g ${m.color ? `style="--tw:${m.color}"` : ""}>${m.wide ? at(0, base, 1, m.draw()) : at(x, m.far ? 200 : base + 2, k, m.draw())}</g>`;
  const waves = () => rect(0, base, 360, 60, "water") + line([[24, 6, 40], [96, 11, 28], [176, 6, 34], [226, 13, 40], [292, 7, 38]].map(([x, y, w]) => `M${x} ${base + y}h${w}`).join(""), "hi", 1.6, 'opacity=".55"');
  const land = !water ? "" : waves() + (t.ground === "beach" ? shape("M0 206C70 196 130 200 190 205S300 202 360 198V240H0Z", "hi", 'style="fill:color-mix(in srgb, var(--hi) 58%, var(--l2))"')
    + [[104, "#D9604C"], [264, "var(--l5)"]].map(([x, c]) => line(`M${x} 214V194`, "l5", 1.6) + `<path d="M${x - 14} 197Q${x} 180 ${x + 14} 197Z" fill="${c}"/>`).join("") : "");
  const boat = { ferry: () => shape("M-24 0H24L16 9H-15Z", "l5") + shape("M-14 0V-8H10V0Z", "hi") + shape("M-6 -8V-14H4V-8Z", "tw"), longtail: () => shape("M-40 -5C-14 4 16 3 42 0L58 -11L52 5C32 12 -20 11 -34 4Z", "l5") + shape("M-14 0v-10q18 -6 36 0v10z", "hs"),
    sailboat: () => at(0, 0, .8, shape("M-22 0H22L15 9H-14Z", "l5") + shape("M-1 -3V-46C12 -34 18 -18 19 -3Z", "hi") + shape("M-4 -3V-38C-12 -26 -16 -14 -17 -3Z", "hs")) }[t.boat]?.() ?? "";
  const plant = { palms: (x, k) => palm(x, 230, 92 * k, "l5", (x < 180 ? 1 : -1) * r(4, 14)), spruces: (x, k) => spruce(x, 224, 58 * k, "l5"), trees: (x, k) => puff(x, 201, 12 * k, "l5"),
    poplars: (x, k) => line(`M${x} 214v-14`, "l5", 2) + shape(`M${x} ${212 - 66 * k}q9 ${28 * k} 0 ${56 * k}q-9 ${-28 * k} 0 ${-56 * k}Z`, "l5"),
    cherry: (x, k) => line(`M${x} 204v24`, "l5", 3) + `<g fill="#EBA0B2"><circle cx="${x}" cy="${200 - 6 * k}" r="${16 * k}"/><circle cx="${x - 13 * k}" cy="200" r="${12 * k}"/><circle cx="${x + 13 * k}" cy="200" r="${12 * k}"/></g><g fill="#FFE9EC"><circle cx="${x - 5}" cy="${194 - 5 * k}" r="2"/><circle cx="${x + 6}" cy="196" r="2"/><circle cx="${x - 9}" cy="202" r="1.600"/></g>` }[t.trees];
  // Trees frame the scene: a big group on one side, a small one on the other; low ones may stand at the landmark's foot
  const heavy = r() < .5, sideTrees = [[10, 1.05], [36, .72], [62, .5]].map(([x, k]) => [x + r(-4, 4), k * (heavy ? (t.trees === "palms" ? .95 : 1.12) : .8)]).concat([[350, 1.05], [324, .74], [300, .5]].map(([x, k]) => [x + r(-4, 4), k * (heavy ? .85 : 1.15)]));
  const foot = !water && main && !main.far && (t.trees === "trees" || t.trees === "cherry") ? [[X - main.w * k1 - 6, .62], [X + main.w * k1 + 8, .7]] : [];
  const trees = plant ? [...sideTrees, ...foot].filter(([x, k]) => k > .62 || (isFree(x - 14, x + 14) && !(main?.far && x > 280))).map(a => plant(...a)).join("") : "";
  const lamp = t.town === "old_town" && !water ? at(left ? 186 : 172, 214, 1, line("M0 0V-34M0 -32q-6 0 -6 5M0 -32q6 0 6 5", "l5", 2) + `<g fill="var(--hi)"><circle cx="-6" cy="-25" r="3"/><circle cx="6" cy="-25" r="3"/><circle cy="-37" r="3"/></g>`) : "";
  const cx = main?.wide ? 178 : left ? 262 : second ? X2 : 112;

  return stars + sun(sx, sy, sr) + sky + back + (main?.far ? paint(main, X, 1) : "")
    + (t.town ? far(...{ skyline: [30, 62], blocks: [20, 48], old_town: [26, 48], roofs: [18, 36], village: [8, 18] }[t.town].map(h => h * (high ? .7 : 1))) : "")
    + (t.town === "skyline" ? downtown(cx, 118 * tall, 74) + (main && !main.far ? downtown(left ? 40 : 330, 66 * tall, 40) : "") : "")
    + (second ? `<g style="--tw:var(--r4);--l4:var(--r4);--hs:var(--l1)">${paint(second, X2, k2)}</g>` : "")
    + (t.town && !main?.wide ? `<g ${t.town === "village" ? `style="--h1:#A9764E;--h2:#87593B;--win:#FFE3A0"` : ""}>${front()}</g>` : "") + (main && !main.wide && !main.far ? paint(main, X, k1) : "")
    + land + (main?.wide ? paint(main) : "") + (boat && at(t.ground === "beach" ? 180 : left ? 222 : 150, base + 6, 1, boat))
    + lamp + trees + ground;
};

// GeoNames id, name, tags
const tagged = [
  [1526384, "Almaty", "alpine snow_peaks blocks kok_tobe spruces"], [2988507, "Paris", "rose old_town eiffel_tower sacre_coeur trees"], [1609350, "Bangkok", "sunset skyline wat_arun thai_hall river longtail palms"],
  [3173435, "Milan", "peach roofs duomo trees"], [5368361, "Los Angeles", "coral skyline hollywood_sign palms"], [625144, "Minsk", "slate blocks city_gates national_library trees"],
  [745044, "Istanbul", "dusk hills roofs blue_mosque galata_tower sea ferry"], [1850147, "Tokyo", "haze volcano skyline tokyo_tower cherry"], [5128581, "New York", "harbor skyline statue_of_liberty empire_state sea ferry"],
  [2179537, "Wellington", "breeze hills blocks beehive funicular sea sailboat"], [1519422, "Semey", "steppe hills blocks suspension_bridge river poplars"],
  [101, "Beach resort", "warm beach skyline sailboat palms"], [202, "Ski resort", "alpine snow_peaks village spruces"],
];

// Colors per color tag, by day and by night. The mockup has its own copy for Paris and Bangkok.
const css = `
.w { --r1: var(--l1); --r2: color-mix(in srgb, var(--l1) 45%, var(--l2)); --r3: color-mix(in srgb, var(--l2) 60%, var(--l3)); --r4: color-mix(in srgb, var(--l2) 35%, var(--l3)); --h1: var(--l3); --h2: var(--l4); --win: var(--hi); --tw: var(--l4); --water: color-mix(in srgb, var(--l3) 55%, var(--l4)); }
.w-almaty { --s1: #93BFDA; --s2: #F8E3C8; --sun: #FFF6DE; --l1: #A9BFCF; --l2: #7F9BB1; --l3: #7FA58C; --l4: #447766; --l5: #28524A; --hi: #FFFFFF; --hs: #D5E2EC; --tw: #5E7C74; --ink: #15303F; }
.w-paris { --s1: #F1BFB0; --s2: #FDEEDC; --sun: #FFF9EE; --l1: #EBC5B5; --l2: #D3A79D; --l3: #A57F85; --l4: #6C5668; --l5: #443A50; --hi: #FFE9B8; --hs: #E3C0B1; --tw: #7A5562; --ink: #43232B; }
.w-bangkok { --s1: #FFC07A; --s2: #FFE9C6; --sun: #FF8F61; --l1: #F6BE8E; --l2: #E0987A; --l3: #A8523F; --l4: #3B8C86; --l5: #17504F; --hi: #FFE2A0; --hs: #F0B467; --tw: #A8523F; --ink: #4A1F12; }
.w-sea { --s1: #A5D8E2; --s2: #FDF0D9; --sun: #FFD27F; --l1: #86C5CF; --l2: #58A7B6; --l3: #358899; --l4: #246B7C; --l5: #174D5D; --hi: #FFFFFF; --hs: #E07B5B; --tw: #246B7C; --ink: #123B47; }
.w-town { --s1: #C6DDC2; --s2: #FCF1D8; --sun: #F8C978; --l1: #C2D6AA; --l2: #9CBD8C; --l3: #739C6E; --l4: #4E7955; --l5: #315641; --hi: #FFF4DC; --hs: #C9694A; --tw: #4E7955; --ink: #23402C; }
.w-milan { --s1: #F2C3B0; --s2: #FCEEDD; --sun: #FFF6E6; --l1: #EACBBC; --l2: #D2A8A0; --l3: #AC8389; --l4: #765A6B; --l5: #4B3A4D; --hi: #FFEAC0; --hs: #B98C97; --tw: #DBB6A8; --ink: #40222D; }
.w-losangeles { --s1: #F4A58A; --s2: #FCE8C2; --sun: #FFE09A; --l1: #EDB59A; --l2: #D49A86; --l3: #B27B7C; --l4: #7D5D6C; --l5: #44394E; --hi: #FFE6A8; --hs: #E6A87E; --tw: #8A6672; --ink: #43222A; }
.w-minsk { --s1: #A9CBDD; --s2: #F4F0DC; --sun: #FFF7E2; --l1: #BED2D6; --l2: #97B1BC; --l3: #708A9A; --l4: #4C6474; --l5: #2B4150; --hi: #FFE9B4; --hs: #C9D8D8; --tw: #DACEB6; --ink: #16303C; }
.w-istanbul { --s1: #F3B792; --s2: #FCE9CC; --sun: #FFE1A0; --l1: #E8BDA4; --l2: #D0968E; --l3: #A97481; --l4: #6D546A; --l5: #3F334E; --hi: #FFE8B4; --hs: #C98C84; --tw: #C68F84; --ink: #3F1D22; }
.w-tokyo { --s1: #A9CBE6; --s2: #FCE9E4; --sun: #FFF0D8; --l1: #D3D5E4; --l2: #B7B6D2; --l3: #9692B8; --l4: #6B6388; --l5: #3E3858; --hi: #FFF0D0; --hs: #E9A9B6; --tw: #D94C4C; --ink: #2A243C; }
.w-newyork { --s1: #A9C3DF; --s2: #FCE3C8; --sun: #FFD9A0; --l1: #D8B9B0; --l2: #B79AA2; --l3: #8A7C99; --l4: #5B5C7E; --l5: #333B58; --hi: #FFE7A8; --hs: #6FA391; --tw: #8FC0AE; --ink: #1B2C43; }
.w-wellington { --s1: #7FB9D9; --s2: #E4F1EC; --sun: #FFF6D8; --l1: #B4CFCE; --l2: #8DB3AF; --l3: #5F8F8C; --l4: #3F6A6E; --l5: #233F4B; --hi: #FFE9B2; --hs: #B7C6BC; --tw: #E7DDC4; --ink: #16313D; }
.w-semey { --s1: #9FC6DE; --s2: #F6EEDB; --sun: #FFF3D2; --l1: #C5D5D8; --l2: #A3BAC1; --l3: #7D9AA4; --l4: #56727E; --l5: #334C5B; --hi: #FFE9B2; --hs: #D8C7A8; --tw: #D9C8AE; --ink: #14303C; }
.night .w { --sun: #F6EACB; --hi: #FFDF9A; }
.night .w-almaty { --s1: #0D1626; --s2: #3A4D69; --l1: #566F8A; --l2: #3C536B; --l3: #2D4F4C; --l4: #1E3B38; --l5: #142825; --hi: #E6EEF5; --hs: #A5B9C9; --tw: #7F98A5; --ink: #F1F5F8; }
.night .w-paris { --s1: #15132C; --s2: #59405F; --l1: #54436A; --l2: #46385B; --l3: #3A2F4C; --l4: #2B243A; --l5: #1E1A2A; --hs: #6B5674; --tw: #E3B667; --ink: #FBEDE6; }
.night .w-bangkok { --s1: #1A1030; --s2: #7A3A58; --sun: #FFAE78; --l1: #5E3560; --l2: #492A52; --l3: #C5864A; --l4: #1F4C58; --l5: #0F2C35; --hs: #8E5A33; --tw: #C5864A; --ink: #FFF1E2; }
.night .w-sea { --s1: #0C1B28; --s2: #34586A; --l1: #2F6071; --l2: #255061; --l3: #1C4051; --l4: #143241; --l5: #0D2430; --hs: #C96A4D; --ink: #EAF6F8; }
.night .w-town { --s1: #101C1A; --s2: #3F5B4E; --l1: #3F5F4E; --l2: #345142; --l3: #294336; --l4: #1F352A; --l5: #15261E; --hs: #A85A40; --ink: #F0F5EA; }
.night .w-milan { --s1: #14112B; --s2: #5D435F; --l1: #514469; --l2: #42385A; --l3: #372F4C; --l4: #29233B; --l5: #1C192B; --hs: #7A5F77; --tw: #C9A88F; --hi: #FFDF9A; --ink: #FBEEE8; }
.night .w-losangeles { --s1: #1A102A; --s2: #7A3F5E; --sun: #FFB37A; --l1: #5E3A60; --l2: #4A2E53; --l3: #3A2547; --l4: #2B1E36; --l5: #1B1528; --hs: #8E5A4C; --tw: #A87463; --hi: #FFDF9A; --ink: #FFF1E6; }
.night .w-minsk { --s1: #0B1927; --s2: #365170; --l1: #35546B; --l2: #2B465C; --l3: #22394D; --l4: #192C3D; --l5: #101F2D; --hs: #4F7088; --tw: #A7B6BA; --hi: #FFDF9A; --ink: #ECF5F8; }
.night .w-istanbul { --s1: #17112B; --s2: #5E3A5E; --l1: #564368; --l2: #453657; --l3: #382B4B; --l4: #2A2139; --l5: #1B1629; --hs: #7E5B72; --tw: #C99885; --hi: #FFDF9A; --ink: #FBEDE6; }
.night .w-tokyo { --s1: #12122B; --s2: #5A3C62; --l1: #57496F; --l2: #463B5C; --l3: #38304C; --l4: #29233B; --l5: #191529; --hs: #A85F7C; --tw: #E56B5A; --hi: #FFDF9A; --ink: #F8EEF4; }
.night .w-newyork { --s1: #10152B; --s2: #3B4268; --sun: #FFD08A; --l1: #3F4566; --l2: #343A59; --l3: #2A304C; --l4: #20263E; --l5: #151A2E; --hs: #5E887F; --tw: #9BBFB0; --hi: #FFDF9A; --ink: #EEF2FA; }
.night .w-wellington { --s1: #0B1C2A; --s2: #2F5568; --l1: #2F5160; --l2: #274550; --l3: #1E3842; --l4: #162B34; --l5: #0E1E26; --hs: #4A6874; --tw: #C9BFA8; --hi: #FFDF9A; --ink: #ECF6F9; }
.night .w-semey { --s1: #0B1826; --s2: #35506B; --l1: #35556B; --l2: #2B475C; --l3: #223A4D; --l4: #192D3D; --l5: #10202C; --hs: #4E6C82; --tw: #A9B6BC; --hi: #FFDF9A; --ink: #ECF5F8; }
.w-mild { --s1: #C5BFE6; --s2: #FDEBD6; --sun: #FFF4DA; --l1: #D8CBE0; --l2: #B3A6CF; --l3: #8A7EB3; --l4: #5F568E; --l5: #3B3563; --hi: #FFE7B0; --hs: #E4DAEA; --ink: #2C2750; }
.w-cold { --s1: #A6D0D8; --s2: #F4F0E4; --sun: #FFF6DE; --l1: #C3DADB; --l2: #97BCC2; --l3: #6797A1; --l4: #41707C; --l5: #244C57; --hi: #FFE9B4; --hs: #DDEAEA; --ink: #17393F; }
.w-dry { --s1: #F7CC94; --s2: #FEF1DA; --sun: #FFF6E2; --l1: #F2D3A8; --l2: #E0B181; --l3: #C48A58; --l4: #9A643D; --l5: #613C28; --hi: #FFEDBE; --hs: #F6E0BE; --ink: #4A2A16; }
.w-warm { --s1: #9BDAC9; --s2: #FFF3CF; --sun: #FFE59A; --l1: #BBE1C8; --l2: #86C8AF; --l3: #4FA391; --l4: #2F7D73; --l5: #185250; --hi: #FFF0B8; --hs: #D9EFDD; --ink: #123F3B; }
.night .w-mild { --s1: #14122B; --s2: #51466F; --l1: #453C66; --l2: #393157; --l3: #2D2748; --l4: #221D39; --l5: #17142A; --hs: #5B5080; --ink: #F3F0FB; }
.night .w-cold { --s1: #0B1A22; --s2: #36586A; --l1: #31515F; --l2: #284451; --l3: #1F3743; --l4: #172A34; --l5: #0F1E26; --hs: #49707F; --ink: #EAF5F7; }
.night .w-dry { --s1: #1E1420; --s2: #6E4640; --l1: #5C3B3B; --l2: #4B3032; --l3: #3B2629; --l4: #2C1C20; --l5: #1E1317; --hs: #7D5345; --ink: #FDF1E4; }
.night .w-warm { --s1: #0A1C22; --s2: #2F5F5C; --l1: #2C5753; --l2: #234946; --l3: #1B3B39; --l4: #142E2E; --l5: #0D2022; --hs: #437A70; --ink: #E9F8F2; }
.built.w-milan { --tw: #8E5566; }
.built.w-minsk { --tw: #35546A; }
.built.w-istanbul { --tw: #8A4B58; }
.built.w-newyork { --tw: var(--l4); }
.built.w-wellington { --tw: #2F5C66; }
.built.w-semey { --tw: #A8644C; }
.w-almaty { --water: #5F93AC; --h1: #D3DEE5; --h2: #B4C6D1; --win: #47717F; }
.w-paris { --water: #8C93AE; }
.w-bangkok { --water: #3B8C86; }
.w-dry { --water: #5F9A9C; }
.night .built.w-milan { --tw: #C9A88F; }
.night .built.w-minsk { --tw: #A7B6BA; }
.night .built.w-istanbul { --tw: #C99885; }
.night .built.w-wellington { --tw: #C9BFA8; }
.night .built.w-semey { --tw: #C08A6C; }
.night .w-almaty { --water: #23455C; --h1: #4A637C; --h2: #38506A; --win: #FFDF9A; }
.night .w-paris { --water: #333A5C; }
.night .w-bangkok { --water: #1F4C58; }
.night .w-dry { --water: #24464F; }
.night .w-mild { --tw: #B9A9DE; }
.night .w-cold { --tw: #9CC3CC; }
.night .w-dry { --tw: #D9A070; }
.night .w-warm { --tw: #8CC9B5; }
.w { --front: var(--l5); position: relative; width: 360px; height: 300px; border-radius: 16px; overflow: hidden; background: linear-gradient(var(--s1), var(--s2) 78%); color: var(--ink); }
.w svg { position: absolute; left: 0; bottom: 0; width: 100%; height: 240px; }
.w b { position: absolute; left: 20px; top: 20px; font: 700 28px/1.2 Onest, system-ui; }
.moon, .stars, .night .sun { display: none; }
.night .moon, .night .stars { display: block; }
body { margin: 20px; display: grid; grid-template-columns: repeat(4, 360px); gap: 12px; background: #EEE4D3; }
`;
const svg = (id, tags) => `<svg class="art" viewBox="0 0 360 240" preserveAspectRatio="xMidYMax slice" aria-hidden="true">${tagArt(id, tags)}</svg>`;
if (process.argv[2] === "svg") console.log(svg(...tagged.filter(([id]) => id === Number(process.argv[3])).map(([id, , tags]) => [id, tags])[0]));
else writeFileSync("testdata/out/scenes.html", `<!doctype html><meta charset="utf-8"><title>Scenes</title><style>${css}</style>` + tagged.map(([id, name, tags]) =>
  ["", "night"].map(n => `<div class="${n}"><div class="w built w-${layers.color[readTags(tags).color]}">${svg(id, tags)}<b>${name}</b></div></div>`).join("")).join(""));
