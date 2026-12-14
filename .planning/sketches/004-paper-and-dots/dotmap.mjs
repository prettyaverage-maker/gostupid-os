// Draws a map as a field of dots from vector tiles: coast as a continuous run of dots,
// land as a sparse grid, green as a denser one, water left empty.
// Needs: npm i @mapbox/vector-tile@2 pbf@4, and curl. Map data (c) OpenStreetMap contributors, via OpenFreeMap.
// usage: node dotmap.mjs <tilesDir> <outDir> [inspect]
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { VectorTile } from '@mapbox/vector-tile';
import Pbf from 'pbf';

const [tilesDir, outDir, mode] = process.argv.slice(2);
const Z = 12;
const tilejson = path.join(tilesDir, 'tilejson.json');
if (!fs.existsSync(tilejson)) execFileSync('curl', ['-sS', '-m', '60', '-o', tilejson, 'https://tiles.openfreemap.org/planet']);
const TPL = JSON.parse(fs.readFileSync(tilejson, 'utf8')).tiles[0];

const mx = (lon) => ((lon + 180) / 360) * 2 ** Z;
const my = (lat) => {
  const r = (lat * Math.PI) / 180;
  return ((1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2) * 2 ** Z;
};

function frame({ lonW, lonE, latTop, W, H }) {
  const x0 = mx(lonW);
  const k = W / (mx(lonE) - x0);
  const y0 = my(latTop);
  return { x0, y0, k, W, H, px: (lon, lat) => [(mx(lon) - x0) * k, (my(lat) - y0) * k] };
}

const cache = new Map();
function tile(tx, ty) {
  const key = `${tx}_${ty}`;
  if (cache.has(key)) return cache.get(key);
  const file = path.join(tilesDir, `${Z}_${key}.pbf`);
  if (!fs.existsSync(file)) {
    const url = TPL.replace('{z}', Z).replace('{x}', tx).replace('{y}', ty);
    execFileSync('curl', ['-sS', '--compressed', '-m', '60', '-o', file, url]);
  }
  const vt = new VectorTile(new Pbf(fs.readFileSync(file)));
  const pick = (name, keep) => {
    const layer = vt.layers[name];
    const out = [];
    if (!layer) return out;
    for (let i = 0; i < layer.length; i++) {
      const f = layer.feature(i);
      if (!keep(f)) continue;
      const rings = f.loadGeometry();
      let x1 = Infinity, y1 = Infinity, x2 = -Infinity, y2 = -Infinity;
      for (const r of rings) for (const p of r) { x1 = Math.min(x1, p.x); y1 = Math.min(y1, p.y); x2 = Math.max(x2, p.x); y2 = Math.max(y2, p.y); }
      out.push({ rings, x1, y1, x2, y2, props: f.properties, extent: layer.extent });
    }
    return out;
  };
  const t = {
    vt,
    water: pick('water', (f) => f.type === 3),
    green: [
      ...pick('park', (f) => f.type === 3),
      ...pick('landcover', (f) => f.type === 3 && ['wood', 'grass'].includes(f.properties.class)),
    ],
    bridges: pick('transportation', (f) => f.type === 2 && f.properties.brunnel === 'bridge' && ['motorway', 'trunk', 'primary'].includes(f.properties.class)),
  };
  cache.set(key, t);
  return t;
}

function inside(f, x, y) {
  if (x < f.x1 || x > f.x2 || y < f.y1 || y > f.y2) return false;
  let c = false;
  for (const r of f.rings) {
    for (let i = 0, j = r.length - 1; i < r.length; j = i++) {
      const a = r[i], b = r[j];
      if ((a.y > y) !== (b.y > y) && x < ((b.x - a.x) * (y - a.y)) / (b.y - a.y) + a.x) c = !c;
    }
  }
  return c;
}

/** 0 water, 1 land, 2 green */
function kind(fr, x, y) {
  const gx = fr.x0 + x / fr.k, gy = fr.y0 + y / fr.k;
  const tx = Math.floor(gx), ty = Math.floor(gy);
  const t = tile(tx, ty);
  const lx = (gx - tx) * 4096, ly = (gy - ty) * 4096;
  for (const f of t.water) if (inside(f, lx, ly)) return 0;
  for (const f of t.green) if (inside(f, lx, ly)) return 2;
  return 1;
}

function draw(fr, pitch, name) {
  const cols = Math.ceil(fr.W / pitch), rows = Math.ceil(fr.H / pitch);
  const g = new Uint8Array(cols * rows);
  for (let j = 0; j < rows; j++) for (let i = 0; i < cols; i++) g[j * cols + i] = kind(fr, (i + 0.5) * pitch, (j + 0.5) * pitch);
  const at = (i, j) => (i < 0 || j < 0 || i >= cols || j >= rows ? -1 : g[j * cols + i]);
  const coast = [], land = [], green = [];
  for (let j = 0; j < rows; j++) {
    for (let i = 0; i < cols; i++) {
      const k = at(i, j);
      if (k === 0) continue;
      const x = +((i + 0.5) * pitch).toFixed(1), y = +((j + 0.5) * pitch).toFixed(1);
      const edge = at(i - 1, j) === 0 || at(i + 1, j) === 0 || at(i, j - 1) === 0 || at(i, j + 1) === 0;
      if (edge) coast.push([x, y]);
      else if (k === 2) { if ((i + j) % 2 === 0) green.push([x, y]); }
      else if (i % 2 === 0 && j % 2 === 0) land.push([x, y]);
    }
  }
  const d = (pts) => pts.map(([x, y]) => `M${x} ${y}h0`).join('');
  const s = pitch / 4;
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${fr.W} ${fr.H}" width="${fr.W}" height="${fr.H}" fill="none" stroke-linecap="round">` +
    `<path d="${d(land)}" stroke="#f4f4f4" stroke-opacity="0.5" stroke-width="${(1.5 * s).toFixed(2)}"/>` +
    `<path d="${d(green)}" stroke="#f4f4f4" stroke-opacity="0.62" stroke-width="${(1.7 * s).toFixed(2)}"/>` +
    `<path d="${d(coast)}" stroke="#f4f4f4" stroke-opacity="0.92" stroke-width="${(1.9 * s).toFixed(2)}"/>` +
    `</svg>`;
  fs.writeFileSync(path.join(outDir, name), svg);
  return { cols, rows, coast: coast.length, land: land.length, green: green.length, bytes: svg.length, water: (x, y) => kind(fr, x, y) === 0 };
}

const big = frame({ lonW: 151.170, lonE: 151.304, latTop: -33.756, W: 390, H: 844 });

if (mode === 'inspect') {
  const t = tile(3768, 2457);
  for (const [name, layer] of Object.entries(t.vt.layers)) {
    const classes = {};
    for (let i = 0; i < layer.length; i++) { const p = layer.feature(i).properties; const c = `${p.class ?? ''}${p.brunnel ? '/' + p.brunnel : ''}`; classes[c] = (classes[c] || 0) + 1; }
    console.log(name, layer.length, JSON.stringify(classes).slice(0, 300));
  }
  process.exit(0);
}

const places = {
  quay: [151.2110, -33.8610], opera: [151.2153, -33.8568], bridgeS: [151.2103, -33.8560], bridgeN: [151.2118, -33.8490],
  zoo: [151.2395, -33.8457], manly: [151.2840, -33.8003], watsons: [151.2815, -33.8433], bondi: [151.2743, -33.8908],
  barangaroo: [151.2015, -33.8617], centennial: [151.2340, -33.8980], garden: [151.2166, -33.8642],
};
const ferry = [
  [151.2112, -33.8605], [151.2135, -33.8555], [151.2200, -33.8520], [151.2330, -33.8535], [151.2480, -33.8565],
  [151.2620, -33.8480], [151.2740, -33.8330], [151.2770, -33.8200], [151.2790, -33.8110], [151.2822, -33.8035], [151.2842, -33.8008],
];

const a = draw(big, 4, 'harbour.svg');
const out = { stats: { cols: a.cols, rows: a.rows, coast: a.coast, land: a.land, green: a.green, bytes: a.bytes }, places: {}, ferry: [], bridges: [] };
for (const [k, [lon, lat]] of Object.entries(places)) { const [x, y] = big.px(lon, lat); out.places[k] = { x: +x.toFixed(1), y: +y.toFixed(1), water: a.water(x, y) }; }
for (const [lon, lat] of ferry) { const [x, y] = big.px(lon, lat); out.ferry.push({ x: +x.toFixed(1), y: +y.toFixed(1), water: a.water(x, y) }); }

// bridges crossing water, as plain lines
for (const [key, t] of cache) {
  const [tx, ty] = key.split('_').map(Number);
  for (const f of t.bridges) {
    for (const r of f.rings) {
      const pts = r.map((p) => [((tx + p.x / 4096) - big.x0) * big.k, ((ty + p.y / 4096) - big.y0) * big.k]);
      const len = pts.slice(1).reduce((s, p, i) => s + Math.hypot(p[0] - pts[i][0], p[1] - pts[i][1]), 0);
      let wet = false;
      for (let i = 1; i < pts.length && !wet; i++) {
        const n = Math.max(1, Math.ceil(Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]) / 1.5));
        for (let q = 0; q <= n && !wet; q++) {
          const x = pts[i - 1][0] + ((pts[i][0] - pts[i - 1][0]) * q) / n, y = pts[i - 1][1] + ((pts[i][1] - pts[i - 1][1]) * q) / n;
          wet = x > 0 && y > 0 && x < big.W && y < big.H && a.water(x, y);
        }
      }
      if (len > 8 && wet) out.bridges.push({ name: f.props.name || '', cls: f.props.class, d: pts.map(([x, y], i) => `${i ? 'L' : 'M'}${x.toFixed(1)} ${y.toFixed(1)}`).join('') });
    }
  }
}

// the folded map's small picture: the same place, coarser
const small = frame({ lonW: 151.150, lonE: 151.324, latTop: -33.770, W: 132, H: 104 });
const b = draw(small, 3, 'harbour-small.svg');
out.small = { coast: b.coast, land: b.land, green: b.green, bytes: b.bytes };
{
  const P = out.ferry.map((p) => [p.x, p.y]);
  let d = `M${P[0][0]} ${P[0][1]}`;
  for (let i = 0; i < P.length - 1; i++) {
    const p0 = P[i - 1] || P[i], p1 = P[i], p2 = P[i + 1], p3 = P[i + 2] || p2;
    d += ` C${(p1[0] + (p2[0] - p0[0]) / 6).toFixed(1)} ${(p1[1] + (p2[1] - p0[1]) / 6).toFixed(1)} ${(p2[0] - (p3[0] - p1[0]) / 6).toFixed(1)} ${(p2[1] - (p3[1] - p1[1]) / 6).toFixed(1)} ${p2[0]} ${p2[1]}`;
  }
  out.ferryPath = d;
  const R = 6371;
  let km = 0;
  for (let i = 1; i < ferry.length; i++) {
    const [o1, a1] = ferry[i - 1], [o2, a2] = ferry[i];
    const x = ((o2 - o1) * Math.PI) / 180 * Math.cos(((a1 + a2) / 2) * Math.PI / 180), y = ((a2 - a1) * Math.PI) / 180;
    km += Math.hypot(x, y) * R;
  }
  out.ferryKm = +km.toFixed(1);
  out.metresPerPx = +(40075016.686 * Math.cos((-33.85 * Math.PI) / 180) / (2 ** Z) / big.k).toFixed(2);
}
fs.writeFileSync(path.join(outDir, 'harbour.json'), JSON.stringify(out, null, 1));
console.log(JSON.stringify(out.stats), JSON.stringify(out.small), 'bridges', out.bridges.length);
console.log(JSON.stringify(out.places));
console.log(JSON.stringify(out.ferry));
