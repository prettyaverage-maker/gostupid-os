// Renders the app's map style, changed by a variant, in headless Chromium with MapLibre GL JS.
// usage: node shoot.mjs <variant.mjs> <out-prefix> <view,view,...>
import { createRequire } from 'node:module';
const { chromium } = createRequire(import.meta.url)('playwright');
import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

const here = path.dirname(new URL(import.meta.url).pathname);
const [variantFile, outPrefix, viewList] = process.argv.slice(2);   // e.g. variant.mjs out/dots harbour12,surry16i
const variant = await import(pathToFileURL(path.resolve(variantFile)).href);
const base = JSON.parse(fs.readFileSync('/home/user/gostupid-os/app/src/main/assets/map/gostupid-dark.json', 'utf8'));

const VIEWS = {
  basin: { center: [151.12, -33.86], zoom: 9.0 },
  harbour: { center: [151.237, -33.84], zoom: 11.3 },
  harbour11: { center: [151.237, -33.84], zoom: 11.0 },
  harbour12: { center: [151.237, -33.84], zoom: 12.0 },
  harbourHalf: { center: [151.237, -33.84], zoom: 11.6 },
  manly: { center: [151.285, -33.805], zoom: 13.0 },
  manlyHalf: { center: [151.285, -33.805], zoom: 13.5 },
  manlyAlmost: { center: [151.285, -33.805], zoom: 13.95 },
  cbd14: { center: [151.2073, -33.8678], zoom: 14.0 },
  cbd15: { center: [151.2073, -33.8678], zoom: 15.2 },
  surry16: { center: [151.2125, -33.8855], zoom: 16.4 },
  surry17: { center: [151.2125, -33.8855], zoom: 17.5 },
  aus: { center: [134.5, -27.0], zoom: 3.0 },
  nsw: { center: [150.6, -33.6], zoom: 7.0 },
  basin9: { center: [151.12, -33.86], zoom: 9.0 },
  surry16i: { center: [151.2125, -33.8855], zoom: 16.0 },
  surry17i: { center: [151.2125, -33.8855], zoom: 17.0 },
  surry18i: { center: [151.2125, -33.8855], zoom: 18.0 },
  cbd14i: { center: [151.2073, -33.8678], zoom: 14.0 },
  cbd15i: { center: [151.2073, -33.8678], zoom: 15.0 },
  parra: { center: [151.0034, -33.8150], zoom: 12.4 },
};

const W = 390, H = 844, DPR = 2;
const browser = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist', '--enable-webgl'] });
const page = await browser.newPage({ viewport: { width: W, height: H }, deviceScaleFactor: DPR });
page.on('console', m => { const t = m.text(); if (!/GPU stall|Automatic fallback/.test(t)) console.log('[page]', m.type(), t.slice(0, 300)); });
page.on('pageerror', e => console.log('[pageerror]', String(e).slice(0, 300)));
await page.setContent(`<!doctype html><html><head><meta charset="utf-8"><style>html,body{margin:0;background:#000}#map{width:${W}px;height:${H}px}.maplibregl-ctrl{display:none!important}</style></head><body><div id="map"></div></body></html>`);
await page.addStyleTag({ path: path.join(here, 'node_modules/maplibre-gl/dist/maplibre-gl.css') });
await page.addScriptTag({ path: path.join(here, 'node_modules/maplibre-gl/dist/maplibre-gl.js') });

const style = variant.style(structuredClone(base));
const images = variant.images ? variant.images(DPR) : [];
const extra = variant.overlay ? variant.overlay() : null;
const first = VIEWS[viewList.split(',')[0]];
await page.evaluate(async ({ style, images, first, extra }) => {
  const map = new maplibregl.Map({ container: 'map', style, center: first.center, zoom: first.zoom, attributionControl: false, fadeDuration: 0, pixelRatio: window.devicePixelRatio, canvasContextAttributes: { preserveDrawingBuffer: true } });
  window.map = map;
  const add = im => {
    if (map.hasImage(im.id)) return;
    const c = document.createElement('canvas'); c.width = im.w; c.height = im.h;
    const g = c.getContext('2d');
    if (im.ground) { g.fillStyle = im.ground; g.fillRect(0, 0, im.w, im.h); }
    for (const d of im.dots) { g.beginPath(); g.fillStyle = d.color; g.arc(d.x, d.y, d.r, 0, Math.PI * 2); g.fill(); }
    map.addImage(im.id, g.getImageData(0, 0, im.w, im.h), { pixelRatio: im.ratio });
  };
  map.on('styleimagemissing', e => { const im = images.find(i => i.id === e.id); if (im) add(im); else console.log('missing image ' + e.id); });
  map.once('styledata', () => images.forEach(add));
  await new Promise(r => map.once('load', r));
  images.forEach(add);
  if (extra) {
    for (const [id, data] of Object.entries(extra.sources)) map.addSource(id, { type: 'geojson', data });
    for (const l of extra.layers) map.addLayer(l);
  }
}, { style, images, first, extra });

for (const name of viewList.split(',')) {
  const v = VIEWS[name];
  if (!v) { console.log('no view', name); continue; }
  await page.evaluate(async v => {
    map.jumpTo({ center: v.center, zoom: v.zoom });
    await new Promise(r => { const t = setTimeout(r, 25000); map.once('idle', () => { clearTimeout(t); r(); }); });
    await new Promise(r => setTimeout(r, 400));
  }, v);
  const file = `${outPrefix}-${name}.png`;
  await page.screenshot({ path: file });
  console.log('wrote', file);
}
await browser.close();
