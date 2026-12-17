// C: still all dots, but bolder: road dots bigger and brighter, land dots fainter, bigger labels.
import * as B from './vB.mjs';
import * as A from './v4.mjs';
const ink = a => `rgba(244,244,244,${a})`;
const z = (...stops) => ['interpolate', ['linear'], ['zoom'], ...stops];
export const images = B.images;
export function style(s) {
  const base = structuredClone(s);
  const a = A.style(structuredClone(base)), b = B.style(structuredClone(base));
  const labels = Object.fromEntries(b.layers.filter(l => l.type === 'symbol').map(l => [l.id, l]));
  const widths = { 'road-minor': [z(14, 1.8, 16, 2.8, 18, 4), 0.8], 'road-secondary': [z(12, 2, 14, 2.6, 16, 3.6, 18, 5), 0.92], 'road-primary': [z(7, 1.4, 11, 2, 13, 2.8, 16, 4.2, 18, 6), 1] };
  a.layers = a.layers.map(l => {
    if (labels[l.id]) return labels[l.id];
    if (widths[l.id]) return { ...l, paint: { ...l.paint, 'line-width': widths[l.id][0], 'line-color': ink(widths[l.id][1]), 'line-dasharray': [0, 1.9] } };
    if (l.id === 'land') return { ...l, paint: { 'background-pattern': 'dot-land' } };
    return l;
  });
  return a;
}
export { overlay } from './v1.mjs';
