// The dot map as a MapLibre style: takes the app's own style and returns it redrawn in dots.
// The numbers here are the ones the renders in this folder were made with.
const ink = a => `rgba(244,244,244,${a})`;
const z = (...stops) => ['interpolate', ['linear'], ['zoom'], ...stops];
export const P = 8;

export function images(r) {
  return [
    { id: 'dot-land', w: P * r, h: P * r, ratio: r, dots: [{ x: 2 * r, y: 2 * r, r: 0.75 * r, color: ink(0.5) }] },
    { id: 'dot-green', w: P * r, h: P * r, ratio: r, ground: '#000', dots: [{ x: 2 * r, y: 2 * r, r: 0.85 * r, color: ink(0.62) }, { x: 6 * r, y: 6 * r, r: 0.85 * r, color: ink(0.62) }] },
  ];
}

export function style(s, o = {}) {
  const by = Object.fromEntries(s.layers.map(l => [l.id, l]));
  const join = o.join ?? 'bevel';
  const round = { 'line-cap': 'round', 'line-join': 'round' };
  const open = f => ['all', f, ['!=', ['get', 'brunnel'], 'bridge']];
  const dotted = (id, width, gap, alpha, minzoom) => ({ ...by[id], ...(minzoom ? { minzoom } : {}), filter: open(by[id].filter), layout: round, paint: { 'line-color': ink(alpha), 'line-width': width, 'line-dasharray': [0, gap] } });
  const carve = id => ({ ...by[id], paint: { ...by[id].paint, 'line-color': '#000000' } });
  const halo = id => ({ ...by[id], paint: { ...by[id].paint, 'text-halo-color': '#000000' } });
  const roadClass = ['match', ['get', 'class'], ['minor', 'service', 'track', 'secondary', 'tertiary', 'primary', 'trunk', 'motorway'], true, false];
  const bigWater = ['all', by.water.filter, ['match', ['get', 'class'], ['pond', 'swimming_pool'], false, true]];
  s.layers = [
    { id: 'background', type: 'background', paint: { 'background-color': '#000000' } },
    { id: 'land', type: 'background', paint: { 'background-pattern': 'dot-land', 'background-opacity': z(12, 1, 15, 0.7) } },
    { ...by.park, paint: { 'fill-pattern': 'dot-green' } },
    { ...by.landcover, paint: { 'fill-pattern': 'dot-green' } },
    { id: 'coast', type: 'line', source: 'omt', 'source-layer': 'water', filter: bigWater, layout: { 'line-cap': 'round', 'line-join': join }, paint: { 'line-color': ink(0.92), 'line-width': 1.9, 'line-dasharray': [0, 2.1], 'line-offset': o.offset ?? -1.3 } },
    { ...by.water, paint: { 'fill-color': '#000000' } },
    carve('waterway'),
    { ...dotted('road-tunnel', 1.2, 3.4, 0.22), minzoom: 14 },
    carve('road-minor-casing'),
    carve('road-major-casing'),
    dotted('road-path', 1.2, 3, 0.35, 16),
    dotted('road-minor', z(14, 1.4, 16, 2.1, 18, 3.0), 2.4, 0.66, 14),
    dotted('road-secondary', z(12, 1.5, 14, 2.0, 16, 2.7, 18, 3.6), 2.3, 0.78, 12),
    dotted('road-primary', z(7, 1.0, 11, 1.5, 13, 2.1, 16, 3.1, 18, 4.2), 2.2, 0.9),
    { ...by['road-motorway'], layout: round, paint: { 'line-color': ink(0.7), 'line-width': z(5, 0.8, 12, 1.2, 16, 2.4) } },
    { id: 'bridge', type: 'line', source: 'omt', 'source-layer': 'transportation', minzoom: 9, filter: ['all', ['==', ['get', 'brunnel'], 'bridge'], roadClass], layout: round, paint: { 'line-color': ink(0.7), 'line-width': z(9, 1, 13, 1.8, 17, 3) } },
    { ...by.rail, filter: ['all', by.rail.filter, ['!=', ['get', 'brunnel'], 'tunnel']], paint: { 'line-color': ink(0.38), 'line-width': 1, 'line-dasharray': [3, 3] } },
    { ...by['boundary-country'], paint: { 'line-color': ink(0.45), 'line-width': 1, 'line-dasharray': [4, 3] } },
    by['water-label'],
    by['poi-dot'], halo('poi-label'), halo('road-label-minor'), halo('road-label-major'),
    halo('place-suburb'), halo('place-town'), halo('place-city'), halo('place-country'),
  ];
  return s;
}

// A made-up route and two pins, only so the renders show how a route sits on the dots.
export function overlay() {
  const line = coords => ({ type: 'Feature', properties: {}, geometry: { type: 'LineString', coordinates: coords } });
  return {
    sources: {
      route: { type: 'FeatureCollection', features: [
        line([[151.2110, -33.8610], [151.2190, -33.8500], [151.2400, -33.8480], [151.2600, -33.8420], [151.2740, -33.8270], [151.2800, -33.8090], [151.2842, -33.8005]]),
        line([[151.2136, -33.8802], [151.2137, -33.8830], [151.2139, -33.8858], [151.2141, -33.8886], [151.2110, -33.8889]]),
      ] },
      pins: { type: 'FeatureCollection', features: [
        { type: 'Feature', properties: { title: 'Manly Wharf' }, geometry: { type: 'Point', coordinates: [151.2842, -33.8005] } },
        { type: 'Feature', properties: { title: 'Circular Quay' }, geometry: { type: 'Point', coordinates: [151.2110, -33.8610] } },
      ] },
    },
    layers: [
      { id: 'routes-casing', type: 'line', source: 'route', layout: { 'line-cap': 'round', 'line-join': 'round' }, paint: { 'line-color': '#000', 'line-width': 9 } },
      { id: 'routes-main', type: 'line', source: 'route', layout: { 'line-cap': 'round', 'line-join': 'round' }, paint: { 'line-color': '#f4f4f4', 'line-width': 3, 'line-dasharray': [2.2, 2] } },
      { id: 'pins-circle', type: 'circle', source: 'pins', paint: { 'circle-radius': 5, 'circle-color': '#fff', 'circle-stroke-color': '#000', 'circle-stroke-width': 2 } },
      { id: 'pins-label', type: 'symbol', source: 'pins', layout: { 'text-field': ['get', 'title'], 'text-font': ['Noto Sans Regular'], 'text-size': 12, 'text-anchor': 'top', 'text-offset': [0, 0.9], 'text-transform': 'uppercase', 'text-letter-spacing': 0.12 }, paint: { 'text-color': '#fff', 'text-halo-color': '#000', 'text-halo-width': 1.5 } },
    ],
  };
}
