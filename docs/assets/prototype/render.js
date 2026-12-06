// usage: node render.js preview  |  node render.js full
const { chromium } = require('/opt/npm-tools/node_modules/playwright');
const { spawn } = require('child_process');
const fs = require('fs');
const path = require('path');
const mode = process.argv[2] || 'preview';
const FPS = 30;

(async () => {
  const browser = await chromium.launch({ executablePath: '/usr/bin/google-chrome' });
  const page = await browser.newPage({ viewport: { width: 1920, height: 1080 } });
  await page.goto('file://' + path.resolve(__dirname, process.env.PAGE||'scenes.html'));
  await page.evaluate(() => document.fonts.ready);
  const DUR = await page.evaluate(() => window.DUR);

  if (mode === 'preview') {
    const shots = JSON.parse(process.env.SHOTS||'[[0,4.5],[1,6.8],[2,4.6]]');
    for (const [s, t] of shots) {
      await page.evaluate(([s, t]) => window.seek(s, t), [s, t]);
      await page.screenshot({ path: path.join(__dirname, `preview_${s}.jpg`), type: 'jpeg', quality: 92 });
    }
  } else {
    const files = [];
    for (let s = 0; s < DUR.length; s++) {
      const tmp = path.join(__dirname, `scene${s}.tmp.mp4`), out = path.join(__dirname, `scene${s}.mp4`);
      const ff = spawn('ffmpeg', ['-y', '-f', 'image2pipe', '-framerate', String(FPS), '-c:v', 'mjpeg', '-i', '-',
        '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '18', '-pix_fmt', 'yuv420p', '-r', String(FPS), tmp], { stdio: ['pipe', 'ignore', 'inherit'] });
      const n = Math.round(DUR[s] * FPS);
      for (let f = 0; f < n; f++) {
        await page.evaluate(([s, t]) => window.seek(s, t), [s, f / FPS]);
        const buf = await page.screenshot({ type: 'jpeg', quality: 92 });
        if (!ff.stdin.write(buf)) await new Promise(r => ff.stdin.once('drain', r));
      }
      ff.stdin.end();
      const code = await new Promise(r => ff.on('close', r));
      if (code !== 0) throw new Error('ffmpeg failed on scene ' + s);
      fs.renameSync(tmp, out); files.push(out);
    }
    fs.writeFileSync(path.join(__dirname, 'list.txt'), files.map(f => `file '${f}'`).join('\n'));
  }
  await browser.close();
})();
