import { ENTER_COST } from './stats';
import { findEdge, hexKey, neighbors, terrainAt } from './hex';
import type { Hex, TroopType, WorldMap } from './types';

export function movePointsFor(troops: TroopType[]): number {
  if (troops.length === 0) return 4;
  let mp = 6;
  for (const t of troops) {
    if (t === 'cavalry') mp = Math.min(mp, 6);
    else if (t === 'siege') mp = Math.min(mp, 3);
    else mp = Math.min(mp, 4);
  }
  return mp;
}

export function enterCost(
  map: WorldMap,
  from: Hex | null,
  to: Hex,
  troops: TroopType[],
  raining: boolean,
): number {
  const terrain = terrainAt(map, to);
  if (terrain === 'peak') return Infinity;
  let cost = ENTER_COST[terrain] ?? 2;
  if (from) {
    const edge = findEdge(map, from, to);
    if (edge?.kind === 'road') cost = Math.min(cost, 1);
    if (edge?.kind === 'bridge') cost += 1;
    if (edge?.kind === 'ferry') cost += 3;
    if (edge && edge.kind === 'river') return Infinity;
  }
  if (troops.includes('cavalry') && (terrain === 'pass' || terrain === 'wetland')) {
    cost += 2;
  }
  if (raining && terrain !== 'city' && terrain !== 'camp' && terrain !== 'fort') {
    const edge = from ? findEdge(map, from, to) : undefined;
    if (edge?.kind !== 'road') cost += 1;
  }
  return cost;
}

function heuristic(a: Hex, b: Hex): number {
  const dq = a.q - b.q;
  const dr = a.r - b.r;
  return Math.max(Math.abs(dq), Math.abs(dr), Math.abs(dq + dr));
}

export function findPath(
  map: WorldMap,
  start: Hex,
  goal: Hex,
  troops: TroopType[],
  raining: boolean,
  avoidKeys: Set<string> = new Set(),
): Hex[] | null {
  const startKey = hexKey(start);
  const goalKey = hexKey(goal);
  if (startKey === goalKey) return [start];

  type Node = { hex: Hex; g: number; f: number };
  const open = new Map<string, Node>();
  const came = new Map<string, string>();
  const gScore = new Map<string, number>();
  open.set(startKey, { hex: start, g: 0, f: heuristic(start, goal) });
  gScore.set(startKey, 0);

  while (open.size) {
    let bestKey = '';
    let bestF = Infinity;
    for (const [k, n] of open) {
      if (n.f < bestF) {
        bestF = n.f;
        bestKey = k;
      }
    }
    const cur = open.get(bestKey)!;
    open.delete(bestKey);
    if (bestKey === goalKey) {
      const path: Hex[] = [];
      let k: string | undefined = bestKey;
      while (k) {
        const [q, r] = k.split(',').map(Number);
        path.push({ q: q!, r: r! });
        k = came.get(k);
      }
      path.reverse();
      return path;
    }
    for (const nb of neighbors(cur.hex)) {
      const nk = hexKey(nb);
      if (!map.hexes[nk]) continue;
      const extra = avoidKeys.has(nk) ? 4 : 0;
      const step = enterCost(map, cur.hex, nb, troops, raining) + extra;
      if (!Number.isFinite(step)) continue;
      const tentative = (gScore.get(bestKey) ?? Infinity) + step;
      if (tentative < (gScore.get(nk) ?? Infinity)) {
        came.set(nk, bestKey);
        gScore.set(nk, tentative);
        open.set(nk, {
          hex: nb,
          g: tentative,
          f: tentative + heuristic(nb, goal),
        });
      }
    }
  }
  return null;
}
