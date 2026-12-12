// Square version of the Ekramy Farouk kufic logo: the word إكرامي re-composed on a 7x7 band grid,
// same language as the wide logo (thick bands, thin cuts, a bar on each side, a window for the name).
// Reading (right to left): إ = right bar | top meander = ك + ر | second line: ا (tall stroke under
// the kaf's arm), م (ring with a slit), ي (drop + tail + two dots) | name window bottom-right.
// Output: logo-square-<colour>.svg/.png-ready SVGs + geometry-square.js (strokes in drawing order, for motion).
// Usage: NODE_PATH=<dir with opentype.js + clipper-lib> node build-square.js
const fs = require('fs');
const path = require('path');
const opentype = require('opentype.js');
const ClipperLib = require('clipper-lib');

const SIZE = 864;                       // 7 bands of 108 + 6 gaps of 18
const band = i => [i * 126, i * 126 + 108];

// strokes = filled rectangles [x0, x1, y0, y1], listed in the order a pen would draw them
const STROKES = [
  { name: 'alef (إ)',        r: [760, 864, 0, 864],   dir: 'D' },
  { name: 'kaf top arm',     r: [122, 742, 0, 108],   dir: 'L', lift: 1 },
  { name: 'kaf left join',   r: [122, 222, 0, 234],   dir: 'D' },
  { name: 'kaf middle arm',  r: [122, 624, 126, 234], dir: 'R' },
  { name: 'kaf right join',  r: [524, 624, 126, 360], dir: 'D' },
  { name: 'baseline',        r: [122, 624, 252, 360], dir: 'L' },
  { name: 'ra',              r: [122, 222, 252, 486], dir: 'D' },
  { name: 'alef (ا)',        r: [642, 742, 126, 612], dir: 'D', lift: 1 },
  { name: 'mim top',         r: [240, 624, 378, 486], dir: 'L', lift: 1 },
  { name: 'mim left side',   r: [240, 380, 378, 612], dir: 'D' },
  { name: 'mim right side',  r: [484, 624, 378, 612], dir: 'D' },
  { name: 'mim base / link', r: [122, 624, 504, 612], dir: 'L' },
  { name: 'ya drop',         r: [122, 222, 504, 738], dir: 'D' },
  { name: 'ya tail',         r: [122, 316, 630, 738], dir: 'R' },
  { name: 'ya dot',          r: [230, 316, 756, 864], dir: 'U', lift: 1 },
  { name: 'ya dot',          r: [122, 212, 756, 864], dir: 'U' },
  { name: 'closing bar',     r: [0, 104, 0, 864],     dir: 'U', lift: 1 },
];
const WINDOW = { x: 334, y: 630, w: 742 - 334, h: SIZE - 630 };

// ---- union of the strokes = the logo ----
const S = 100;
const rectPath = ([x0, x1, y0, y1]) => [[x0, y0], [x1, y0], [x1, y1], [x0, y1]].map(([X, Y]) => ({ X: X * S, Y: Y * S }));
const c = new ClipperLib.Clipper(), union = new ClipperLib.Paths();
c.AddPaths(STROKES.map(s => rectPath(s.r)), ClipperLib.PolyType.ptSubject, true);
c.Execute(ClipperLib.ClipType.ctUnion, union, ClipperLib.PolyFillType.pftNonZero, ClipperLib.PolyFillType.pftNonZero);
const toD = paths => paths.map(p => 'M' + p.map(q => `${q.X / S} ${q.Y / S}`).join('L') + 'Z').join('');
const kufic = toD(union);

// ---- the name, two lines in the window ----
const buf = fs.readFileSync(path.join(__dirname, 'BarlowSemiCondensed-Regular.ttf'));
const font = opentype.parse(buf.buffer.slice(buf.byteOffset, buf.byteOffset + buf.byteLength));
const capRatio = font.tables.os2.sCapHeight / font.unitsPerEm;
const LINES = ['EKRAMY', 'FAROUK'];
const tx0 = WINDOW.x + 14, tx1 = 742;
const inkWidth = (str, size) => {                     // advance width minus the last glyph's right bearing
  const g = font.stringToGlyphs(str), last = g[g.length - 1];
  return font.getAdvanceWidth(str, size) - (last.advanceWidth - last.getMetrics().xMax) * size / font.unitsPerEm;
};
// one cap height for both lines: as big as fits the band height (92) and the width of the wider word
const capH = Math.min(92, ...LINES.map(w => 92 * (tx1 - tx0) / inkWidth(w, 92 / capRatio)));
const size = capH / capRatio;
let textD = '';
const letters = [];
LINES.forEach((word, li) => {
  const [top] = band(5 + li);
  const base = top + 54 + capH / 2;                   // centred in its band
  const tracking = ((tx1 - tx0) - inkWidth(word, size)) / (word.length - 1);
  let x = tx0;
  for (const ch of word) {
    const d = font.getPath(ch, x, base, size).toPathData(2);
    textD += d; letters.push({ ch, d });
    x += font.getAdvanceWidth(ch, size) + tracking;
  }
});

const geo = { W: SIZE, H: SIZE, kufic, text: textD, letters, window: WINDOW,
  strokes: STROKES.map(s => ({ x: s.r[0], y: s.r[2], w: s.r[1] - s.r[0], h: s.r[3] - s.r[2], dir: s.dir, lift: s.lift || 0 })) };
fs.writeFileSync(path.join(__dirname, 'geometry-square.json'), JSON.stringify(geo));
fs.writeFileSync(path.join(__dirname, 'geometry-square.js'), 'window.GEO = ' + JSON.stringify(geo) + ';\n');

const PAD = 40;
const svg = fill => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${-PAD} ${-PAD} ${SIZE + 2 * PAD} ${SIZE + 2 * PAD}" width="${SIZE + 2 * PAD}" height="${SIZE + 2 * PAD}">
<title>Ekramy Farouk</title>
<path fill="${fill}" fill-rule="nonzero" d="${kufic}${textD}"/>
</svg>
`;
const variants = { cream: '#efe3d6', white: '#ffffff', black: '#111111', orange: '#c8702c' };
for (const [name, col] of Object.entries(variants)) fs.writeFileSync(path.join(__dirname, `logo-square-${name}.svg`), svg(col));
console.log('pieces:', union.length, 'name cap height:', capH.toFixed(1));
