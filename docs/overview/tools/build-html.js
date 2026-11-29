// Erzeugt docs/overview/index.html aus apps.json (statisch, ohne JS)
// Aufruf: node build-html.js
const fs = require('fs');
const path = require('path');
const { OV, apps, bundle } = require('./lib.js');

const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');

// Bildgröße aus dem Datei-Header (WebP/PNG), für width/height gegen Layout-Sprünge
function imgSize(rel) {
  const b = fs.readFileSync(path.join(OV, rel));
  if (b.toString('ascii', 1, 4) === 'PNG') return [b.readUInt32BE(16), b.readUInt32BE(20)];
  const t = b.toString('ascii', 12, 16);
  if (t === 'VP8X') return [1 + b.readUIntLE(24, 3), 1 + b.readUIntLE(27, 3)];
  if (t === 'VP8L') { const v = b.readUInt32LE(21); return [(v & 0x3fff) + 1, ((v >> 14) & 0x3fff) + 1]; }
  if (t === 'VP8 ') return [b.readUInt16LE(26) & 0x3fff, b.readUInt16LE(28) & 0x3fff];
  throw new Error(`Bildformat unbekannt: ${rel}`);
}

// Store-Links; leeres Feld = (noch) nicht im Store
const PLAY = 'https://play.google.com/store/apps/details?id=', APPLE = 'https://apps.apple.com/app/id';
const link = (url, label) => `<a href="${esc(url)}" target="_blank" rel="noopener">${label}</a>`;
function stores(a) {
  const l = [a.appstore && link(APPLE + a.appstore, 'App Store'), a.play && link(PLAY + a.play, 'Google Play')].filter(Boolean);
  return l.length ? `      <p class="stores">${l.join(' ')}</p>\n` : '';
}

const cards = apps().map(a => {
  const [sw, sh] = imgSize(a.shot);
  return `    <article class="card${a.landscape ? ' wide' : ''}" id="${esc(a.id)}" style="--a:${esc(a.accent)}">
      <header>
        <img class="icon" src="${esc(a.icon)}" alt="" width="96" height="96">
        <div class="title">
          <h2>${esc(a.id)}</h2>
          <p class="cat">${esc(a.cat)}</p>
        </div>
        <span class="nr">${esc(a.nr)}</span>
      </header>
      <figure class="shot"><img src="${esc(a.shot)}" alt="${esc(a.id)}: ${esc(a.cat)}" width="${sw}" height="${sh}" loading="lazy"></figure>
      <ul>
${a.text.map(t => `        <li>${esc(t)}</li>`).join('\n')}
      </ul>
${stores(a)}    </article>`;
}).join('\n');

// Bundle-Karte zentriert unter dem Raster, darunter alle enthaltenen App-Icons
const b = bundle();
const all = apps();
const included = all.map(a => `      <img src="${esc(a.icon)}" alt="${esc(a.id)}" title="${esc(a.id)}" width="96" height="96" loading="lazy">`).join('\n');
const bundleCard = `  <section class="card bundle" id="bundle" style="--a:${esc(b.accent)}">
    <header>
      <img class="icon" src="${esc(b.icon)}" alt="" width="96" height="96">
      <div class="title">
        <h2>${esc(b.id)}</h2>
        <p class="cat">${esc(b.cat)}</p>
      </div>
      <span class="price">${esc(b.price)}</span>
    </header>
    <ul>
${b.text.map(t => `      <li>${esc(t)}</li>`).join('\n')}
    </ul>
    <p class="stores">${b.play ? link(PLAY + b.play, 'Google Play') : '<span class="soon">Google Play: bald verfügbar</span>'}</p>
    <p class="incl">${all.length} Apps enthalten</p>
    <div class="apps">
${included}
    </div>
  </section>`;

const html = `<!doctype html>
<html lang="de">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>xapient apps – Übersicht</title>
  <meta name="description" content="xapient apps: eine Familie kleiner, werbefreier Android-Apps.">
  <link rel="stylesheet" href="style.css">
</head>
<body>
  <!-- Generiert von tools/build-html.js aus apps.json, nicht von Hand ändern -->
  <header class="top">
    <h1>xapient apps</h1>
    <p>Eine Familie kleiner, werbefreier Android-Apps: ruhig, hübsch, ohne Tracking und ohne Internet.</p>
  </header>
  <main class="grid">
${cards}
  </main>
${bundleCard}
  <footer class="bottom">
    <p>Freie Software unter GPLv3.</p>
  </footer>
</body>
</html>
`;
fs.writeFileSync(path.join(OV, 'index.html'), html);
console.log('index.html');
