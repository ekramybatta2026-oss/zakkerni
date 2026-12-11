// Renders index.html frame by frame and encodes artivity-motion.mp4 (silent) and artivity-motion-sfx.mp4.
// Usage: node export.js [fps]
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const FPS = Number(process.argv[2] || 60);
const ALPHA = process.argv.includes('--alpha');
const dir = __dirname;
const framesDir = path.join(dir, 'frames');

(async () => {
  fs.rmSync(framesDir, { recursive: true, force: true });
  fs.mkdirSync(framesDir);
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1080, height: 1080 } });
  await page.goto('file://' + path.join(dir, 'index.html') + (ALPHA ? '?export&alpha' : '?export'));
  await page.evaluate(() => window.ready);
  const duration = await page.evaluate(() => window.DURATION);
  const total = Math.round(duration * FPS);
  for (let i = 0; i < total; i++) {
    const data = await page.evaluate(t => { render(t); return document.getElementById('c').toDataURL('image/png'); }, i / FPS);
    fs.writeFileSync(path.join(framesDir, `f${String(i).padStart(4, '0')}.png`), Buffer.from(data.split(',')[1], 'base64'));
  }
  await browser.close();

  const input = ['-y', '-framerate', String(FPS), '-i', path.join(framesDir, 'f%04d.png')];
  if (ALPHA) {
    const sfx = path.join(dir, 'sfx.wav'), withAudio = fs.existsSync(sfx) ? ['-i', sfx, '-shortest'] : [];
    // ProRes 4444 with alpha: Premiere, Final Cut, DaVinci Resolve, After Effects
    execFileSync('ffmpeg', [...input, ...withAudio, '-c:v', 'prores_ks', '-profile:v', '4444', '-pix_fmt', 'yuva444p10le',
      '-alpha_bits', '16', '-vendor', 'apl0', ...(withAudio.length ? ['-c:a', 'pcm_s16le'] : []),
      path.join(dir, 'artivity-motion-alpha.mov')], { stdio: 'inherit' });
    // VP9 WebM with alpha: web pages, OBS, Canva
    execFileSync('ffmpeg', [...input, ...withAudio, '-c:v', 'libvpx-vp9', '-pix_fmt', 'yuva420p', '-b:v', '0', '-crf', '20',
      '-row-mt', '1', '-auto-alt-ref', '0', ...(withAudio.length ? ['-c:a', 'libopus', '-b:a', '192k'] : []),
      path.join(dir, 'artivity-motion-alpha.webm')], { stdio: 'inherit' });
  } else {
    const enc = [...input, '-c:v', 'libx264', '-preset', 'slow', '-crf', '16', '-pix_fmt', 'yuv420p', '-movflags', '+faststart'];
    execFileSync('ffmpeg', [...enc, path.join(dir, 'artivity-motion.mp4')], { stdio: 'inherit' });
    if (fs.existsSync(path.join(dir, 'sfx.wav'))) {
      execFileSync('ffmpeg', ['-y', '-i', path.join(dir, 'artivity-motion.mp4'), '-i', path.join(dir, 'sfx.wav'),
        '-c:v', 'copy', '-c:a', 'aac', '-b:a', '256k', '-shortest', path.join(dir, 'artivity-motion-sfx.mp4')], { stdio: 'inherit' });
    }
  }
  fs.rmSync(framesDir, { recursive: true, force: true });
})();
