// Renders a storyboard into one silent MP4, scene by scene.
//   node render.mjs --check [--preview]
//   node render.mjs --input <input.json> --template <dir> --out <dir> [--home <dir>] [--preview]
// --home is the home folder of Chromium only: the container root is read-only, and Node keeps its own home
// to find the browser that Playwright installed.
// input.json holds {"storyboard": {...}, "crumb": "...", "durations": [..] (optional)}.
// Progress goes to stderr; the last stdout line is one JSON object with the result.
// Exit codes: 0 done, 1 failed, 3 a required program is missing (stdout names it).
import { chromium } from 'playwright-core';
import { spawn, spawnSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

const FPS = 30;
const WIDTH = 1920;
const HEIGHT = 1080;
const JPEG_QUALITY = 92;
const MISSING = 3;

function options(argv) {
  const out = { preview: false, check: false };
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === '--preview') out.preview = true;
    else if (a === '--check') out.check = true;
    else if (['--input', '--template', '--out', '--home'].includes(a) && i + 1 < argv.length) out[a.slice(2)] = argv[++i];
    else throw new Error('unknown argument: ' + a);
  }
  return out;
}

const LAUNCH = { args: ['--disable-dev-shm-usage', '--disable-gpu', '--font-render-hinting=none'] };

// Names the first required program that is missing, or returns null; a preview needs no ffmpeg. Starting the
// browser once is the only check that covers both the full Chromium and the headless shell that Playwright uses.
async function missingProgram(preview) {
  if (!preview) {
    const ffmpeg = spawnSync('ffmpeg', ['-hide_banner', '-version'], { stdio: 'ignore' });
    if (ffmpeg.error || ffmpeg.status !== 0) return { missing: 'ffmpeg', detail: 'ffmpeg is not on the PATH' };
  }
  try {
    await (await chromium.launch(LAUNCH)).close();
  } catch (failure) {
    const first = String(failure && failure.message || failure).split('\n')[0];
    return { missing: 'chromium', detail: 'Chromium for Playwright does not start: ' + first };
  }
  return null;
}

function encoder(file) {
  const ff = spawn('ffmpeg', ['-y', '-loglevel', 'error', '-f', 'image2pipe', '-framerate', String(FPS), '-c:v', 'mjpeg',
    '-i', '-', '-vf', 'scale=in_range=full:out_range=tv,format=yuv420p', '-color_range', 'tv', '-c:v', 'libx264',
    '-preset', 'veryfast', '-crf', '18', '-r', String(FPS), file],
    { stdio: ['pipe', 'ignore', 'inherit'] });
  const done = new Promise((resolve, reject) => {
    ff.on('error', reject);
    ff.on('close', code => (code === 0 ? resolve() : reject(new Error('ffmpeg failed on ' + path.basename(file)))));
  });
  return { ff, done };
}

function join(files, list, video) {
  fs.writeFileSync(list, files.map(f => `file '${path.basename(f)}'`).join('\n') + '\n');
  const result = spawnSync('ffmpeg', ['-y', '-loglevel', 'error', '-f', 'concat', '-safe', '0', '-i', path.basename(list),
    '-c', 'copy', '-movflags', '+faststart', path.basename(video)], { cwd: path.dirname(list), stdio: ['ignore', 'ignore', 'inherit'] });
  if (result.status !== 0) throw new Error('ffmpeg could not join the scenes');
}

async function render(o) {
  const input = JSON.parse(fs.readFileSync(o.input, 'utf8'));
  fs.mkdirSync(o.out, { recursive: true });
  const browser = await chromium.launch(o.home ? { ...LAUNCH, env: { ...process.env, HOME: o.home } } : LAUNCH);
  try {
    const page = await browser.newPage({ viewport: { width: WIDTH, height: HEIGHT }, deviceScaleFactor: 1 });
    // The template is local; nothing may leave the machine.
    await page.route('**/*', route => (route.request().url().startsWith('file:') ? route.continue() : route.abort()));
    await page.goto(pathToFileURL(path.resolve(o.template, 'index.html')).href);
    const loaded = await page.evaluate(async ([storyboard, settings]) => {
      const timing = window.mbve.load(storyboard, settings);
      return { ...timing, fonts: await window.mbve.fontsReady() };
    }, [input.storyboard, { crumb: input.crumb || '', durations: input.durations }]);
    if (!loaded.fonts.inter || !loaded.fonts.fira) {
      throw new Error('a brand font did not load from the template: ' + JSON.stringify(loaded.fonts));
    }
    const shot = async (scene, t) => {
      await page.evaluate(([s, at]) => window.seek(s, at), [scene, t]);
      return page.screenshot({ type: 'jpeg', quality: JPEG_QUALITY });
    };
    const durations = loaded.durations;
    if (o.preview) {
      const previews = [];
      for (let s = 0; s < durations.length; s++) {
        const file = path.join(o.out, `preview-${String(s).padStart(2, '0')}.jpg`);
        fs.writeFileSync(file, await shot(s, loaded.busy[s]));
        previews.push(path.basename(file));
      }
      return { previews, durations, seconds: durations.reduce((a, b) => a + b, 0) };
    }
    const scenes = [];
    for (let s = 0; s < durations.length; s++) {
      const file = path.join(o.out, `scene-${String(s).padStart(2, '0')}.mp4`);
      const { ff, done } = encoder(file);
      const frames = Math.round(durations[s] * FPS);
      for (let f = 0; f < frames; f++) {
        const frame = await shot(s, f / FPS);
        if (!ff.stdin.write(frame)) await new Promise(r => ff.stdin.once('drain', r));
      }
      ff.stdin.end();
      await done;
      scenes.push(file);
      process.stderr.write(`scene ${s + 1}/${durations.length}: ${frames} frames\n`);
    }
    const video = path.join(o.out, 'video.mp4');
    join(scenes, path.join(o.out, 'scenes.txt'), video);
    return { video: path.basename(video), scenes: scenes.map(f => path.basename(f)), durations,
      seconds: durations.reduce((a, b) => a + b, 0) };
  } finally {
    await browser.close();
  }
}

async function main() {
  const o = options(process.argv.slice(2));
  const missing = await missingProgram(o.preview);
  if (o.check || missing) {
    process.stdout.write(JSON.stringify(missing || { ok: true }) + '\n');
    return missing ? MISSING : 0;
  }
  if (!o.input || !o.template || !o.out) throw new Error('--input, --template and --out are required');
  process.stdout.write(JSON.stringify(await render(o)) + '\n');
  return 0;
}

main().then(code => process.exit(code), failure => {
  process.stderr.write('render failed: ' + (failure && failure.message ? failure.message : failure) + '\n');
  process.exit(1);
});
