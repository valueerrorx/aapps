// Erzeugt docs/overview/index.html aus apps.json (statisch, ohne JS)
// Aufruf: node build-html.js | node build-html.js --site <xapients.solutions-Repo> (braucht Canvas)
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
const site = process.argv.indexOf('--site');
if (site < 0) {
  fs.writeFileSync(path.join(OV, 'index.html'), html);
  console.log('index.html');
} else buildSite(path.resolve(process.argv[site + 1]));

// xapients.solutions: Karten in die Marker-Blöcke der index.html, Bilder nach assets/aapps/
async function buildSite(dir) {
  const { createCanvas, loadImage } = require('./lib.js').canvas();
  const out = path.join(dir, 'assets/aapps');
  fs.mkdirSync(out, { recursive: true });
  // Icon klein als WebP, Screenshot ist schon WebP
  async function icon(rel, name) {
    const c = createCanvas(128, 128);
    c.getContext('2d').drawImage(await loadImage(path.join(OV, rel)), 0, 0, 128, 128);
    fs.writeFileSync(path.join(out, name), c.toBuffer('image/webp', 85));
    return `./assets/aapps/${name}`;
  }
  const btn = (url, label) => `<a class="store-btn" href="${esc(url)}" target="_blank" rel="noopener">${label} ↗</a>`;
  const ic = {};
  for (const a of all) ic[a.id] = await icon(a.icon, `${a.id}-icon.webp`);
  const cardsSite = all.map(a => {
    const [sw, sh] = imgSize(a.shot);
    fs.copyFileSync(path.join(OV, a.shot), path.join(out, `${a.id}-shot.webp`));
    const st = [a.appstore && btn(APPLE + a.appstore, 'App Store'), a.play && btn(PLAY + a.play, 'Google Play')].filter(Boolean);
    return `    <!-- ${esc(a.id)} -->
    <div class="project-card card-app fadeup" style="--card-accent:${esc(a.accent)}1f">
      <div class="card-screenshot">
        <img src="./assets/aapps/${esc(a.id)}-shot.webp" alt="${esc(a.id)} Screenshot" width="${sw}" height="${sh}" loading="lazy">
      </div>
      <div class="card-body">
        <div class="card-icon"><img src="${ic[a.id]}" alt="" width="34" height="34"></div>
        <div class="card-title">${esc(a.id)}</div>
        <div class="card-desc">${a.text.map(esc).join(' ')}</div>
        <div class="card-tags">
          <span class="tag">${esc(a.cat)}</span>
          <span class="tag">Offline</span>
          <span class="tag">Open Source</span>
        </div>
${st.length ? `        <div class="card-stores">${st.join(' ')}</div>\n` : ''}      </div>
    </div>`;
  }).join('\n\n');
  // Bundle als letzte Karte im Raster, Icon-Raster der Apps statt Screenshot
  const bundleSite = `    <!-- ${esc(b.id)} -->
    <div class="project-card card-app bundle-card fadeup" style="--card-accent:${esc(b.accent)}1f">
      <div class="card-screenshot">
        <div class="bundle-apps">
${all.map(a => `          <img src="${ic[a.id]}" alt="${esc(a.id)}" title="${esc(a.id)}" width="36" height="36" loading="lazy">`).join('\n')}
        </div>
      </div>
      <div class="card-body">
        <div class="card-icon"><img src="${await icon(b.icon, 'bundle-icon.webp')}" alt="" width="34" height="34"></div>
        <div class="card-title">${esc(b.id)}</div>
        <div class="card-desc">${b.text.map(esc).join(' ')}</div>
        <div class="card-tags">
          <span class="tag">${esc(b.cat)}</span>
          <span class="tag">${esc(b.price)}</span>
          <span class="tag">${all.length} Apps</span>
        </div>
        <div class="card-stores">${b.play ? btn(PLAY + b.play, 'Google Play') : '<span class="store-soon">Google Play: bald verfügbar</span>'}</div>
      </div>
    </div>`;
  const file = path.join(dir, 'index.html');
  const re = /(<!-- aapps:cards:start[^>]*-->)[\s\S]*?(\n\s*<!-- aapps:cards:end -->)/;
  let s = fs.readFileSync(file, 'utf8');
  if (!re.test(s)) throw new Error(`Marker aapps:cards fehlt in ${file}`);
  s = s.replace(re, (m, a, z) => a + '\n' + cardsSite + '\n\n' + bundleSite + z);
  fs.writeFileSync(file, s);
  console.log(`${file}, ${all.length} Karten + Bundle`);
}
