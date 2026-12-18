import type { Hex, MapEdge, Terrain, WorldMap } from './types';

export function hexKey(h: Hex): string {
  return `${h.q},${h.r}`;
}

export function parseHexKey(key: string): Hex {
  const [q, r] = key.split(',').map(Number);
  return { q: q!, r: r! };
}

export function hexEq(a: Hex, b: Hex): boolean {
  return a.q === b.q && a.r === b.r;
}

/** Axial hex distance. */
export function hexDistance(a: Hex, b: Hex): number {
  const dq = a.q - b.q;
  const dr = a.r - b.r;
  return Math.max(Math.abs(dq), Math.abs(dr), Math.abs(dq + dr));
}

const DIRS: Hex[] = [
  { q: 1, r: 0 },
  { q: 1, r: -1 },
  { q: 0, r: -1 },
  { q: -1, r: 0 },
  { q: -1, r: 1 },
  { q: 0, r: 1 },
];

export function neighbors(h: Hex): Hex[] {
  return DIRS.map((d) => ({ q: h.q + d.q, r: h.r + d.r }));
}

export function edgeKey(a: Hex, b: Hex): string {
  const [x, y] = [hexKey(a), hexKey(b)].sort();
  return `${x}|${y}`;
}

export function findEdge(map: WorldMap, a: Hex, b: Hex): MapEdge | undefined {
  const key = edgeKey(a, b);
  return map.edges.find((e) => edgeKey(e.a, e.b) === key);
}

export function terrainAt(map: WorldMap, h: Hex): Terrain {
  return map.hexes[hexKey(h)] ?? 'peak';
}

/** Pointy-top axial to screen for 2.5D-ish board. */
export function hexToPixel(h: Hex, size: number): { x: number; y: number } {
  const x = size * (Math.sqrt(3) * h.q + (Math.sqrt(3) / 2) * h.r);
  const y = size * ((3 / 2) * h.r);
  return { x, y };
}

export function pixelToHex(x: number, y: number, size: number): Hex {
  const q = ((Math.sqrt(3) / 3) * x - (1 / 3) * y) / size;
  const r = ((2 / 3) * y) / size;
  return hexRound(q, r);
}

function hexRound(q: number, r: number): Hex {
  const s = -q - r;
  let rq = Math.round(q);
  let rr = Math.round(r);
  const rs = Math.round(s);
  const qDiff = Math.abs(rq - q);
  const rDiff = Math.abs(rr - r);
  const sDiff = Math.abs(rs - s);
  if (qDiff > rDiff && qDiff > sDiff) rq = -rr - rs;
  else if (rDiff > sDiff) rr = -rq - rs;
  return { q: rq, r: rr };
}

export function createEmptyMap(width: number, height: number): WorldMap {
  const hexes: Record<string, Terrain> = {};
  for (let r = 0; r < height; r++) {
    for (let q = 0; q < width; q++) {
      hexes[hexKey({ q, r })] = 'plain';
    }
  }
  return { hexes, edges: [], width, height };
}
