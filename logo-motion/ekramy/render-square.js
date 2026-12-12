// Square logo: transparent PNGs (3000 px) of every logo-square-*.svg + previews (1080x1080) and an avatar mock-up.
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path');
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 944, height: 944 }, deviceScaleFactor: 3000 / 944 });
  for (const f of fs.readdirSync(__dirname).filter(f => /^logo-square-.*\.svg$/.test(f))) {
    await p.setContent(`<body style="margin:0;background:transparent">${fs.readFileSync(path.join(__dirname, f), 'utf8')}</body>`);
    await p.locator('svg').screenshot({ path: path.join(__dirname, f.replace('.svg', '.png')), omitBackground: true });
  }
  const m = await b.newPage({ viewport: { width: 1080, height: 1080 } });
  const logo = (c, w) => fs.readFileSync(path.join(__dirname, `logo-square-${c}.svg`), 'utf8').replace('<svg ', `<svg style="width:${w}px;height:${w}px;position:relative" `);
  const grain = `<svg style="position:absolute;inset:0;width:100%;height:100%;mix-blend-mode:multiply;opacity:.5"><filter id="n"><feTurbulence type="fractalNoise" baseFrequency=".9" numOctaves="3" seed="4"/><feColorMatrix values="0 0 0 0 .55  0 0 0 0 .3  0 0 0 0 .1  0 0 0 1.2 0"/></filter><rect width="100%" height="100%" filter="url(#n)"/></svg>`;
  const orange = 'radial-gradient(circle at 45% 40%,#e0954a,#c06a26 60%,#8f4515)';
  const page = (bg, c, w, extra = '') => `<body style="margin:0;width:1080px;height:1080px;display:flex;align-items:center;justify-content:center;position:relative;overflow:hidden;background:${bg}">${extra}${logo(c, w)}</body>`;
  const shots = [['preview-square-orange', orange, 'cream', 860, grain], ['preview-square-dark', 'radial-gradient(circle at 50% 45%,#2a2a2e,#0d0d0f)', 'cream', 860],
    ['preview-square-light', '#f4efe8', 'orange', 860]];
  for (const [name, bg, c, w, extra] of shots) { await m.setContent(page(bg, c, w, extra)); await m.screenshot({ path: path.join(__dirname, name + '.png') }); }
  // profile picture: the platform's circular crop
  await m.setContent(`<body style="margin:0;width:1080px;height:1080px;display:flex;align-items:center;justify-content:center;gap:70px;background:#f0f0f0">
    ${[420, 180, 80].map(s => `<div style="width:${s}px;height:${s}px;border-radius:50%;overflow:hidden;position:relative;display:flex;align-items:center;justify-content:center;background:${orange};box-shadow:0 4px 18px rgba(0,0,0,.18)">${grain}${logo('cream', s * .68)}</div>`).join('')}</body>`);
  await m.screenshot({ path: path.join(__dirname, 'preview-square-avatar.png') });
  await b.close();
})();
