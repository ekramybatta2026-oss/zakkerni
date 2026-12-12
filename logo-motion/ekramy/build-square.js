// Square version of the Ekramy Farouk logo: the SAME design as the wide logo (same strokes, same cuts,
// same reading), squeezed horizontally — the long kashida runs are shortened and the bands made taller
// until the whole mark is a square. Name moves to two lines inside the (now taller) bottom window.
// Output: logo-square-<colour>.svg + geometry-square.js
// Usage: NODE_PATH=<dir with opentype.js + clipper-lib> node build-square.js
const fs = require('fs');
const path = require('path');
const opentype = require('opentype.js');
const ClipperLib = require('clipper-lib');

const G = 30;                                   // cut width
// columns, left to right (same order as in the wide logo; widths in brackets are the wide logo's)
const COL = {
  bar: 104,       // left / right bars                  (104)
  tooth: 86,      // the two dots of ya                  (86-90)
  mid: 150,       // between the dots and the mim        (179)
  side: 86,       // mim sides                           (86 / 108)
  dash: 100,      // mim counter (the short slit)        (99)
  join: 100,      // kaf join                            (101)
  run: 150,       // kaf long run                        (494)  <- most of the squeeze happens here
  drop: 105,      // right drop                          (105)
};
// x positions, built left to right
let x = 0; const X = {};
const put = (name, w, gap = true) => { X[name] = x; x += w; X[name + 'End'] = x; if (gap) x += G; };
put('lbar', COL.bar);
put('t1', COL.tooth);                           // gap after t1 = ya dot gap (and the inner vertical cut above it)
put('t2', COL.tooth);
put('mid', COL.mid);                            // gap after mid = V1
put('mL', COL.side, false);
put('dash', COL.dash, false);
put('mR', COL.side);                            // gap after mim = V2
put('join', COL.join, false);
put('run', COL.run, false);
put('drop', COL.drop);                          // gap after drop = beside the alef
put('rbar', COL.bar, false);
const SIZE = x;                                 // width ...
const B = (SIZE - 4 * G) / 5;                   // ... and the band height that makes it a square
const row = i => i * (B + G), gapY = i => row(i) + B;

const L1 = X.t1, R1 = X.drop + COL.drop;        // interior edges
const V1 = X.midEnd, V2 = X.mREnd, V3 = X.t1End, V4 = X.dash;
const cuts = [
  [X.lbarEnd, 0, G, SIZE],                      // beside the left bar
  [R1, 0, G, SIZE],                             // beside the alef
  [L1, gapY(0), V1 + G - L1, G], [V1, 0, G, gapY(0) + G],
  [X.dash, gapY(0), COL.dash, G],               // mim counter
  [V2, 0, G, gapY(1) + G],
  [X.run, gapY(0), R1 - X.run, G],
  [V3, gapY(1), X.drop - V3, G],
  [V3, gapY(1), G, gapY(2) + G - gapY(1)],
  [V3, gapY(2), R1 - V3, G],
  [V1, gapY(2), G, gapY(3) + G - gapY(2)],
  [L1, gapY(3), V1 + G - L1, G],
  [X.t1End, gapY(3), G, SIZE - gapY(3)], [X.t2End, gapY(3), G, SIZE - gapY(3)],
  [V4, gapY(3), R1 - V4, SIZE - gapY(3) + 1],   // window for the name
];

const S = 100;
const rectPath = (x, y, w, h) => [[x, y], [x + w, y], [x + w, y + h], [x, y + h]].map(([a, b]) => ({ X: Math.round(a * S), Y: Math.round(b * S) }));
const c = new ClipperLib.Clipper(), out = new ClipperLib.Paths();
c.AddPaths([rectPath(0, 0, SIZE, SIZE)], ClipperLib.PolyType.ptSubject, true);
c.AddPaths(cuts.map(r => rectPath(...r)), ClipperLib.PolyType.ptClip, true);
c.Execute(ClipperLib.ClipType.ctDifference, out, ClipperLib.PolyFillType.pftNonZero, ClipperLib.PolyFillType.pftNonZero);
const kufic = out.map(p => 'M' + p.map(q => `${q.X / S} ${q.Y / S}`).join('L') + 'Z').join('');

// ---- name: two lines in the bottom window ----
const buf = fs.readFileSync(path.join(__dirname, 'BarlowSemiCondensed-Regular.ttf'));
const font = opentype.parse(buf.buffer.slice(buf.byteOffset, buf.byteOffset + buf.byteLength));
const capRatio = font.tables.os2.sCapHeight / font.unitsPerEm;
const ink = (str, size) => {
  const g = font.stringToGlyphs(str), last = g[g.length - 1];
  return font.getAdvanceWidth(str, size) - (last.advanceWidth - last.getMetrics().xMax) * size / font.unitsPerEm;
};
const LINES = ['EKRAMY', 'FAROUK'];
const tx0 = V4 + G + 4, tx1 = R1 - 8;
const lineGap = B * 0.16;
const capH = Math.min((B - lineGap - 10) / 2, ...LINES.map(w => 92 * (tx1 - tx0) / ink(w, 92 / capRatio)));
const size = capH / capRatio;
const top = row(4), blockH = capH * 2 + lineGap, firstBase = top + (B - blockH) + capH;   // sits on the bottom like the wide logo
let textD = ''; const letters = [];
LINES.forEach((word, li) => {
  const base = firstBase + li * (capH + lineGap);
  const tracking = ((tx1 - tx0) - ink(word, size)) / (word.length - 1);
  let tx = tx0;
  for (const ch of word) {
    const d = font.getPath(ch, tx, base, size).toPathData(2);
    textD += d; letters.push({ ch, d });
    tx += font.getAdvanceWidth(ch, size) + tracking;
  }
});

const geo = { W: SIZE, H: SIZE, B, G, kufic, text: textD, letters, cuts };
fs.writeFileSync(path.join(__dirname, 'geometry-square.json'), JSON.stringify(geo));
fs.writeFileSync(path.join(__dirname, 'geometry-square.js'), 'window.GEO = ' + JSON.stringify(geo) + ';\n');

const PAD = Math.round(SIZE * 0.035);
const svg = fill => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${-PAD} ${-PAD} ${SIZE + 2 * PAD} ${SIZE + 2 * PAD}" width="${SIZE + 2 * PAD}" height="${SIZE + 2 * PAD}">
<title>Ekramy Farouk</title>
<path fill="${fill}" fill-rule="nonzero" d="${kufic}${textD}"/>
</svg>
`;
const variants = { cream: '#efe3d6', white: '#ffffff', black: '#111111', orange: '#c8702c' };
for (const [name, col] of Object.entries(variants)) fs.writeFileSync(path.join(__dirname, `logo-square-${name}.svg`), svg(col));
console.log(`square ${SIZE} x ${SIZE}, band ${B.toFixed(1)}, name cap ${capH.toFixed(1)}`);
