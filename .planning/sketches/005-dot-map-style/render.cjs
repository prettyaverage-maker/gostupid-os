// Renders a style with MapLibre Native's own core (the engine the Android app uses), for a check
// beside the browser render. usage: xvfb-run -a node render.cjs <style.json> <images.json> <out.raw> <lon> <lat> <zoom>
const mbgl = require('@maplibre/maplibre-gl-native');
const fs = require('node:fs');
const zlib = require('node:zlib');
const { execFile } = require('node:child_process');
const [styleFile, imagesFile, out, lon, lat, zoom] = process.argv.slice(2);
const RATIO = 3, W = 390, H = 844;

function get(url, cb) {
  execFile('curl', ['-s', '-f', '--compressed', '-m', '40', url], { encoding: 'buffer', maxBuffer: 64 << 20 }, (err, body) => {
    if (err) return cb(null, {});          // a missing tile is an empty tile
    if (body.length > 2 && body[0] === 0x1f && body[1] === 0x8b) body = zlib.gunzipSync(body);
    cb(null, { data: body });
  });
}
const map = new mbgl.Map({ request: (req, cb) => get(req.url, cb), ratio: RATIO });
map.load(JSON.parse(fs.readFileSync(styleFile, 'utf8')));

// The pattern images: dots drawn by supersampling into premultiplied RGBA at the device's pixel ratio.
function colour(c) { const m = /rgba\((\d+),(\d+),(\d+),([\d.]+)\)/.exec(c); return m ? [+m[1], +m[2], +m[3], +m[4]] : c === '#000' ? [0, 0, 0, 1] : [244, 244, 244, 1]; }
for (const im of JSON.parse(fs.readFileSync(imagesFile, 'utf8'))) {
  const w = im.w * RATIO, h = im.h * RATIO, buf = Buffer.alloc(w * h * 4), S = 4;
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    let r = 0, g = 0, b = 0, a = 0;
    if (im.ground) a = 1;
    for (const d of im.dots) {
      let cover = 0;
      for (let sy = 0; sy < S; sy++) for (let sx = 0; sx < S; sx++) {
        const px = (x + (sx + .5) / S) / RATIO, py = (y + (sy + .5) / S) / RATIO;
        if ((px - d.x) ** 2 + (py - d.y) ** 2 <= d.r ** 2) cover++;
      }
      const [cr, cg, cb, ca] = colour(d.color), k = cover / (S * S) * ca;
      r = cr * k + r * (1 - k); g = cg * k + g * (1 - k); b = cb * k + b * (1 - k); a = k + a * (1 - k);
    }
    const i = (y * w + x) * 4;
    buf[i] = Math.round(r); buf[i + 1] = Math.round(g); buf[i + 2] = Math.round(b); buf[i + 3] = Math.round(a * 255);
  }
  map.addImage(im.id, buf, { width: w, height: h, pixelRatio: RATIO });
}
map.render({ zoom: +zoom, center: [+lon, +lat], width: W, height: H }, (err, buffer) => {
  if (err) { console.error('render failed', err); process.exit(1); }
  fs.writeFileSync(out, buffer);
  console.log('wrote', out, buffer.length, 'bytes', W * RATIO, 'x', H * RATIO);
  map.release();
  process.exit(0);
});
