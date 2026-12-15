// Writes the finished style of a variant as JSON: node emit.mjs v4.mjs out/dots-style.json
import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
const [variantFile, out] = process.argv.slice(2);
const v = await import(pathToFileURL(path.resolve(variantFile)).href);
const base = JSON.parse(fs.readFileSync('/home/user/gostupid-os/app/src/main/assets/map/gostupid-dark.json', 'utf8'));
const s = v.style(structuredClone(base));
fs.writeFileSync(out, JSON.stringify(s, null, 1));
fs.writeFileSync(out.replace(/\.json$/, '.images.json'), JSON.stringify(v.images(1), null, 1));
console.log('layers', s.layers.length, 'bytes', fs.statSync(out).size);
