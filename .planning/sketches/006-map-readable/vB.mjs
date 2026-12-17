// B: lines for roads and coast, dots only as texture for land and green. Bigger, brighter labels.
const ink = a => `rgba(244,244,244,${a})`;
const z = (...stops) => ['interpolate', ['linear'], ['zoom'], ...stops];
const P = 8;
export function images(r) {
  return [
    { id: 'dot-land', w: P * r, h: P * r, ratio: r, dots: [{ x: 2 * r, y: 2 * r, r: 0.7 * r, color: ink(0.26) }] },
    { id: 'dot-green', w: P * r, h: P * r, ratio: r, ground: '#000', dots: [{ x: 2 * r, y: 2 * r, r: 0.8 * r, color: ink(0.42) }, { x: 6 * r, y: 6 * r, r: 0.8 * r, color: ink(0.42) }] },
  ];
}
export function style(s) {
  const by = Object.fromEntries(s.layers.map(l => [l.id, l]));
  const round = { 'line-cap': 'round', 'line-join': 'round' };
  const line = (id, width, alpha, minzoom) => ({ ...by[id], ...(minzoom ? { minzoom } : {}), layout: round, paint: { 'line-color': ink(alpha), 'line-width': width } });
  const carve = id => ({ ...by[id], paint: { ...by[id].paint, 'line-color': '#000000' } });
  const label = (id, color, grow = 1.18) => {
    const l = by[id], size = l.layout['text-size'];
    const bigger = typeof size === 'number' ? Math.round(size * grow * 10) / 10 : size.map((v, i) => (i >= 4 && i % 2 === 0) ? Math.round(v * grow * 10) / 10 : v);
    return { ...l, layout: { ...l.layout, 'text-size': bigger }, paint: { ...l.paint, 'text-color': color, 'text-halo-color': '#000000', 'text-halo-width': 1.8 } };
  };
  s.layers = [
    { id: 'background', type: 'background', paint: { 'background-color': '#000000' } },
    { id: 'land', type: 'background', paint: { 'background-pattern': 'dot-land' } },
    { ...by.park, paint: { 'fill-pattern': 'dot-green' } },
    { ...by.landcover, paint: { 'fill-pattern': 'dot-green' } },
    { ...by.water, paint: { 'fill-color': '#000000' } },
    carve('waterway'),
    { id: 'coast', type: 'line', source: 'omt', 'source-layer': 'water', filter: ['all', by.water.filter, ['match', ['get', 'class'], ['pond', 'swimming_pool'], false, true]], layout: round, paint: { 'line-color': ink(0.55), 'line-width': 1 } },
    carve('road-minor-casing'),
    carve('road-major-casing'),
    { ...by['road-path'], minzoom: 16, layout: round, paint: { 'line-color': ink(0.3), 'line-width': 1, 'line-dasharray': [1, 2] } },
    line('road-minor', z(14, 0.8, 16, 2.2, 18, 7), 0.42, 14),
    line('road-secondary', z(12, 0.9, 14, 1.6, 16, 3.6, 18, 10), 0.6, 12),
    line('road-primary', z(7, 0.7, 11, 1.2, 13, 2.2, 16, 5, 18, 13), 0.8),
    line('road-motorway', z(5, 0.8, 11, 1.6, 13, 2.8, 16, 6, 18, 14), 0.95),
    { ...by.rail, filter: ['all', by.rail.filter, ['!=', ['get', 'brunnel'], 'tunnel']], paint: { 'line-color': ink(0.35), 'line-width': 1, 'line-dasharray': [3, 3] } },
    { ...by['boundary-country'], paint: { 'line-color': ink(0.45), 'line-width': 1, 'line-dasharray': [4, 3] } },
    label('water-label', '#8c8c8c', 1.1),
    by['poi-dot'], label('poi-label', '#b4b4b4'), label('road-label-minor', '#c8c8c8'), label('road-label-major', '#f4f4f4'),
    label('place-suburb', '#d0d0d0'), label('place-town', '#f4f4f4'), label('place-city', '#ffffff'), label('place-country', '#d0d0d0'),
  ];
  return s;
}
export { overlay } from './v1.mjs';
