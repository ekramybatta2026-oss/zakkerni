// Renders transparent PNGs (3840 px wide) of every logo-*.svg, plus two preview mockups.
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path');
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 1744, height: 692 }, deviceScaleFactor: 3840 / 1744 });
  for (const f of fs.readdirSync(__dirname).filter(f => /^logo-(?!square).*\.svg$/.test(f))) {
    await p.setContent(`<body style="margin:0;background:transparent">${fs.readFileSync(path.join(__dirname, f), 'utf8')}</body>`);
    await p.locator('svg').screenshot({ path: path.join(__dirname, f.replace('.svg', '.png')), omitBackground: true });
  }
  // mockups
  const m = await b.newPage({ viewport: { width: 1920, height: 1080 } });
  const logo = c => fs.readFileSync(path.join(__dirname, `logo-${c}.svg`), 'utf8').replace('<svg ', '<svg style="width:1240px;height:auto;position:relative" ');
  const grain = `<svg style="position:absolute;inset:0;width:100%;height:100%;mix-blend-mode:multiply;opacity:.55"><filter id="n"><feTurbulence type="fractalNoise" baseFrequency=".9" numOctaves="3" seed="4"/><feColorMatrix values="0 0 0 0 .55  0 0 0 0 .3  0 0 0 0 .1  0 0 0 1.2 0"/></filter><rect width="100%" height="100%" filter="url(#n)"/></svg>`;
  const page = (bg, c, extra = '') => `<body style="margin:0;width:1920px;height:1080px;display:flex;align-items:center;justify-content:center;position:relative;overflow:hidden;background:${bg}">${extra}${logo(c)}</body>`;
  await m.setContent(page('radial-gradient(circle at 45% 40%,#e0954a,#c06a26 60%,#8f4515)', 'cream', grain));
  await m.screenshot({ path: path.join(__dirname, 'preview-orange.png') });
  await m.setContent(page('radial-gradient(circle at 50% 45%,#2a2a2e,#0d0d0f)', 'cream'));
  await m.screenshot({ path: path.join(__dirname, 'preview-dark.png') });
  await m.setContent(page('#f4efe8', 'orange'));
  await m.screenshot({ path: path.join(__dirname, 'preview-light.png') });
  await b.close();
})();
