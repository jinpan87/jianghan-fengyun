import { hexDistance } from './hex';
import { poolFighting, postScore } from './stats';
import { executeSortie, setMarch, type PlayerOrder } from './turn';
import type { City, WorldState } from './types';

/** Simple utility AI: develop or sortie toward nearest enemy city. */
export function planAiOrders(world: WorldState, factionId: string): PlayerOrder[] {
  const faction = world.factions.find((f) => f.id === factionId);
  if (!faction || faction.isPlayer) return [];

  const cities = world.cities.filter((c) => c.factionId === factionId);
  const enemies = world.cities.filter((c) => c.factionId !== factionId);
  const orders: PlayerOrder[] = [];

  for (const city of cities) {
    // Light civil actions encoded as immediate mutations during planning for AI
    developCity(world, city);

    const fighting = poolFighting(city.pool);
    const reserve = Math.max(2000, 4000);
    if (fighting - reserve < 1500) continue;

    const target = enemies
      .map((e) => ({ e, d: hexDistance(city.hex, e.hex) }))
      .sort((a, b) => a.d - b.d)[0]?.e;
    if (!target) continue;

    const officers = world.officers.filter(
      (o) => o.cityId === city.id && !o.armyId && !o.capturedBy,
    );
    const general = officers
      .map((o) => ({ o, p: world.people[o.personId]! }))
      .filter((x) => x.p)
      .sort((a, b) => b.p.stats.lead - a.p.stats.lead)[0];
    if (!general) continue;

    const strategist = officers
      .filter((o) => o.id !== general.o.id)
      .map((o) => ({ o, p: world.people[o.personId]! }))
      .sort((a, b) => b.p.stats.intel - a.p.stats.intel)[0];

    const takeInf = Math.min(city.pool.infantry, Math.floor((fighting - reserve) * 0.4));
    const takeSpear = Math.min(city.pool.spear, Math.floor((fighting - reserve) * 0.25));
    const takeCav = Math.min(city.pool.cavalry, Math.floor((fighting - reserve) * 0.2));
    const takeArch = Math.min(city.pool.archer, Math.floor((fighting - reserve) * 0.15));
    const total = takeInf + takeSpear + takeCav + takeArch;
    if (total < 1500) continue;

    const food = Math.min(city.food - 500, Math.ceil((total / 100) * 1.2 * 12));
    if (food < 200) continue;

    const aggressive = faction.personality === 'aggressive';
    if (!aggressive && city.loyalty < 70) continue;

    orders.push({
      type: 'sortie',
      cityId: city.id,
      generalId: general.o.id,
      strategistId: strategist?.o.id ?? null,
      lieutenantIds: officers
        .filter((o) => o.id !== general.o.id && o.id !== strategist?.o.id)
        .slice(0, 2)
        .map((o) => o.id),
      retinueIds: [],
      formation: aggressive ? 'wedge' : 'balanced',
      troops: {
        infantry: takeInf,
        spear: takeSpear,
        cavalry: takeCav,
        archer: takeArch,
      },
      food,
      target: target.hex,
    });
  }

  // Existing armies march to nearest enemy city
  for (const army of world.armies.filter(
    (a) => a.factionId === factionId && a.status === 'field',
  )) {
    const target = enemies
      .map((e) => ({ e, d: hexDistance(army.hex, e.hex) }))
      .sort((a, b) => a.d - b.d)[0]?.e;
    if (target) {
      orders.push({
        type: 'march',
        armyId: army.id,
        path: [],
      });
      setMarch(world, army.id, target.hex);
    }
  }

  return orders;
}

function developCity(world: WorldState, city: City): void {
  const gov = city.governorId
    ? world.officers.find((o) => o.id === city.governorId)
    : null;
  const person = gov ? world.people[gov.personId] : null;
  if (!person) return;
  if (city.gold < 120) return;
  // Prefer commerce then agri
  if (city.commerce < city.agri && city.gold >= 120) {
    city.gold -= 120;
    const e = postScore('commerce', person.stats);
    const cap = 85;
    const gain = Math.floor((2 + e / 15) * (1 - 0.6 * (city.commerce / cap)));
    city.commerce = Math.min(cap, city.commerce + gain);
  } else if (city.gold >= 120) {
    city.gold -= 120;
    const e = postScore('agri', person.stats);
    const cap = 85;
    const gain = Math.floor((2 + e / 15) * (1 - 0.6 * (city.agri / cap)));
    city.agri = Math.min(cap, city.agri + gain);
  }
}

export function runAiPlanning(world: WorldState): PlayerOrder[] {
  const all: PlayerOrder[] = [];
  for (const f of world.factions.filter((x) => !x.isPlayer)) {
    for (const order of planAiOrders(world, f.id)) {
      if (order.type === 'sortie') {
        executeSortie(world, order);
      } else {
        all.push(order);
      }
    }
  }
  return all;
}
