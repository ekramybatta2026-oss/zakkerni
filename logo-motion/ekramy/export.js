// Renders index.html frame by frame, builds the sound from its timeline, and encodes:
//   node export.js [fps]          -> ekramy-motion.mp4 (silent) + ekramy-motion-sfx.mp4
//   node export.js [fps] --alpha  -> ekramy-motion-alpha.mov (ProRes 4444) + ekramy-motion-alpha.webm (VP9)
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const FPS = Number(process.argv[2] || 60);
const ALPHA = process.argv.includes('--alpha');
const dir = __dirname, framesDir = path.join(dir, 'frames');
const out = name => path.join(dir, name);

(async () => {
  fs.rmSync(framesDir, { recursive: true, force: true });
  fs.mkdirSync(framesDir);
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1920, height: 1080 } });
  await page.goto('file://' + out('index.html') + (ALPHA ? '?export&alpha' : '?export'));
  await page.evaluate(() => window.ready);
  fs.writeFileSync(out('timeline.json'), JSON.stringify(await page.evaluate(() => window.TIMELINE), null, 1));
  execFileSync('python3', [out('make_sfx.py')], { stdio: 'inherit' });

  const duration = await page.evaluate(() => window.DURATION);
  const total = Math.round(duration * FPS);
  for (let i = 0; i < total; i++) {
    const data = await page.evaluate(t => { render(t); return document.getElementById('c').toDataURL('image/png'); }, i / FPS);
    fs.writeFileSync(path.join(framesDir, `f${String(i).padStart(4, '0')}.png`), Buffer.from(data.split(',')[1], 'base64'));
  }
  await browser.close();

  const input = ['-y', '-framerate', String(FPS), '-i', path.join(framesDir, 'f%04d.png')];
  const audio = ['-i', out('sfx.wav'), '-shortest'];
  const run = args => execFileSync('ffmpeg', ['-v', 'error', ...args], { stdio: 'inherit' });
  if (ALPHA) {
    run([...input, ...audio, '-c:v', 'prores_ks', '-profile:v', '4444', '-pix_fmt', 'yuva444p10le',
      '-alpha_bits', '16', '-vendor', 'apl0', '-c:a', 'pcm_s16le', out('ekramy-motion-alpha.mov')]);
    run([...input, ...audio, '-c:v', 'libvpx-vp9', '-pix_fmt', 'yuva420p', '-b:v', '0', '-crf', '22',
      '-row-mt', '1', '-auto-alt-ref', '0', '-c:a', 'libopus', '-b:a', '192k', out('ekramy-motion-alpha.webm')]);
  } else {
    run([...input, '-c:v', 'libx264', '-preset', 'slow', '-crf', '17', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', out('ekramy-motion.mp4')]);
    run(['-y', '-i', out('ekramy-motion.mp4'), ...audio, '-c:v', 'copy', '-c:a', 'aac', '-b:a', '256k', out('ekramy-motion-sfx.mp4')]);
  }
  fs.rmSync(framesDir, { recursive: true, force: true });
})();
