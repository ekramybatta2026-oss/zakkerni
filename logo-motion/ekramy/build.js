// Builds the Ekramy Farouk square-kufic logo as clean vector geometry.
// Output: logo-<colour>.svg (single compound path, transparent cut-outs) + geometry.json for the motion version.
// Usage: NODE_PATH=<dir with opentype.js + clipper-lib> node build.js
const fs = require('fs');
const path = require('path');
const opentype = require('opentype.js');
const ClipperLib = require('clipper-lib');

// ---- grid: 5 bands of B with gaps of G; bars of BAR on both ends ----
const B = 108, G = 18, BAR = 104;
const H = 5 * B + 4 * G;                 // 612
const WIDTH = 1664;
const row = i => i * (B + G);            // top of band i
const gap = i => row(i) + B;             // top of the gap under band i
const RX = WIDTH - BAR;                  // right bar starts here (1560)
const L1 = BAR + G;                      // interior starts (122)
const R1 = RX - G;                       // interior ends (1542)
const V1 = 513, V2 = 824, V3 = 222, V4 = 632;   // vertical cut positions (left edge)

// cut-outs (x, y, w, h) — the gaps between the kufic strokes
const cuts = [
  [BAR, 0, G, H],                        // gap beside the left bar
  [R1, 0, G, H],                         // gap beside the right alef
  // band 0 / gap 0
  [L1, gap(0), V1 + G - L1, G], [V1, 0, G, gap(0) + G],
  [617, gap(0), 99, G],                  // short dash
  [V2, 0, G, gap(1) + G],
  [943, gap(0), R1 - 943, G],
  // gap 1 + gap 2 (the long inner loop)
  [V3, gap(1), 1437 - V3, G],
  [V3, gap(1), G, gap(2) + G - gap(1)],
  [V3, gap(2), R1 - V3, G],
  // gap 3, left part
  [V1, gap(2), G, gap(3) + G - gap(2)],
  [L1, gap(3), V1 + G - L1, G],
  [212, gap(3), G, H - gap(3)], [316, gap(3), G, H - gap(3)],
  // bottom-right window that holds the name
  [V4, gap(3), R1 - V4, H - gap(3) + 1],
];

const S = 100;                           // clipper works in integers
const rectPath = (x, y, w, h) => [[x, y], [x + w, y], [x + w, y + h], [x, y + h]].map(([X, Y]) => ({ X: X * S, Y: Y * S }));
function clip(type, subj, clp) {
  const c = new ClipperLib.Clipper(), out = new ClipperLib.Paths();
  c.AddPaths(subj, ClipperLib.PolyType.ptSubject, true);
  c.AddPaths(clp, ClipperLib.PolyType.ptClip, true);
  c.Execute(type, out, ClipperLib.PolyFillType.pftNonZero, ClipperLib.PolyFillType.pftNonZero);
  return out;
}
const kufic = clip(ClipperLib.ClipType.ctDifference, [rectPath(0, 0, WIDTH, H)], cuts.map(c => rectPath(...c)));
const toD = paths => paths.map(p => 'M' + p.map(q => `${q.X / S} ${q.Y / S}`).join('L') + 'Z').join('');

// ---- the name, set in the bottom-right window ----
const buf = fs.readFileSync(path.join(__dirname, process.env.FONT || 'BarlowSemiCondensed-Regular.ttf'));
const font = opentype.parse(buf.buffer.slice(buf.byteOffset, buf.byteOffset + buf.byteLength));
const NAME = 'EKRAMY FAROUK';
const capH = 92;                                   // cap height in logo units
const size = capH / (font.tables.os2.sCapHeight / font.unitsPerEm);
const x0 = V4 + G + 4, x1 = R1 - 12, base = H - 12;     // text box
const natural = font.getAdvanceWidth(NAME, size);
const glyphs = font.stringToGlyphs(NAME);
const last = glyphs[glyphs.length - 1];
const tracking = ((x1 - x0) - natural + (last.advanceWidth - last.getMetrics().xMax) * size / font.unitsPerEm) / (NAME.length - 1);
let x = x0, textD = '';
const letters = [];
for (const ch of NAME) {
  const p = font.getPath(ch, x, base, size);
  const d = p.toPathData(2);
  if (ch !== ' ') { textD += d; letters.push({ ch, d }); }
  x += font.getAdvanceWidth(ch, size) + tracking;
}

const d = toD(kufic);
fs.writeFileSync(path.join(__dirname, 'geometry.json'), JSON.stringify({ W: WIDTH, H, kufic: d, text: textD, letters, cuts }, null, 0));
fs.writeFileSync(path.join(__dirname, 'geometry.js'), 'window.GEO = ' + fs.readFileSync(path.join(__dirname, 'geometry.json'), 'utf8') + ';\n');

const PAD = 40;
const svg = (fill, bg) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${-PAD} ${-PAD} ${WIDTH + 2 * PAD} ${H + 2 * PAD}" width="${WIDTH + 2 * PAD}" height="${H + 2 * PAD}">
<title>Ekramy Farouk</title>
${bg ? `<rect x="${-PAD}" y="${-PAD}" width="${WIDTH + 2 * PAD}" height="${H + 2 * PAD}" fill="${bg}"/>\n` : ''}<path fill="${fill}" fill-rule="evenodd" d="${d}${textD}"/>
</svg>
`;
const variants = { cream: '#efe3d6', white: '#ffffff', black: '#111111', orange: '#c8702c' };
for (const [name, col] of Object.entries(variants)) fs.writeFileSync(path.join(__dirname, `logo-${name}.svg`), svg(col));
console.log('paths:', kufic.length, 'tracking:', tracking.toFixed(2), 'font size:', size.toFixed(1));
