// Holt Icons und Screenshots aus den App-Branches nach docs/overview/img
// Aufruf: node collect.js [app,...]
const fs = require('fs');
const path = require('path');
const { OV, canvas, gitFile, apps, bundle } = require('./lib.js');
const { createCanvas, loadImage } = canvas();
const { renderLevel } = require('./glidr-level.js');

const ICON = 256, SHOT_H = 1080, SHOT_W = 1600;

// Auf Maximalgröße verkleinern, nie vergrößern
function fit(src, maxW, maxH) {
  const s = Math.min(1, maxW / src.width, maxH / src.height);
  const c = createCanvas(Math.round(src.width * s), Math.round(src.height * s));
  c.getContext('2d').drawImage(src, 0, 0, c.width, c.height);
  return c;
}

// Um 90° im Uhrzeigersinn drehen (Querformat-Spiele hochkant ins Raster)
function rot90(src) {
  const c = createCanvas(src.height, src.width), g = c.getContext('2d');
  g.translate(src.height, 0); g.rotate(Math.PI / 2); g.drawImage(src, 0, 0);
  return c;
}

// Mittig auf Seitenverhältnis w/h zuschneiden (wie die App-Shots 1076×2396, ~9:20)
const APP_RATIO = 1076 / 2396;
function crop(src, ratio) {
  const w = Math.min(src.width, Math.round(src.height * ratio)), h = Math.min(src.height, Math.round(src.width / ratio));
  const c = createCanvas(w, h);
  c.getContext('2d').drawImage(src, (w - src.width) / 2, (h - src.height) / 2);
  return c;
}

async function collect(a) {
  const s = a.source;
  const icon = await loadImage(gitFile(s.ref, s.icon));
  let shot = s.shot.startsWith('level:') ? (await renderLevel(s.shot.slice(6))).canvas : await loadImage(gitFile(s.ref, s.shot));
  if (s.rotate === 90) shot = crop(rot90(shot), APP_RATIO);
  fs.writeFileSync(path.join(OV, a.icon), fit(icon, ICON, ICON).toBuffer('image/png'));
  fs.writeFileSync(path.join(OV, a.shot), fit(shot, SHOT_W, SHOT_H).toBuffer('image/webp', 90));
  console.log(a.id, 'ok');
}

(async () => {
  fs.mkdirSync(path.join(OV, 'img'), { recursive: true });
  const only = process.argv[2] && process.argv[2].split(',');
  for (const a of apps()) if (!only || only.includes(a.id)) await collect(a);
  // Bundle-Karte: nur Icon
  if (!only || only.includes('bundle')) {
    const b = bundle();
    fs.writeFileSync(path.join(OV, b.icon), fit(await loadImage(gitFile(b.source.ref, b.source.icon)), ICON, ICON).toBuffer('image/png'));
    console.log('bundle ok');
  }
})();
