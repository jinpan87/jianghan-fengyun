import { resolvePairStrike } from './combat';
import { settleCityDecade } from './economy';
import { hexDistance, hexEq, hexKey, terrainAt } from './hex';
import { findPath, movePointsFor } from './pathfinding';
import {
  armyMen,
  armyWounded,
  cityCapacity,
  dailyFoodNeed,
  emptyPool,
  leadCap,
  poolTotal,
} from './stats';
import type {
  Army,
  City,
  FormationSlot,
  FormationTemplate,
  Hex,
  TroopPool,
  TroopType,
  WorldState,
} from './types';

export interface MarchOrder {
  type: 'march';
  armyId: string;
  path: Hex[];
}

export interface SortieOrder {
  type: 'sortie';
  cityId: string;
  generalId: string;
  strategistId: string | null;
  lieutenantIds: string[];
  retinueIds: string[];
  formation: FormationTemplate;
  troops: Partial<Record<TroopType, number>>;
  food: number;
  target: Hex;
}

export type PlayerOrder = MarchOrder | SortieOrder;

function pushEvent(world: WorldState, text: string, kind: 'info' | 'battle' | 'economy' | 'system' = 'info') {
  world.events.unshift({
    day: world.dayInDecade,
    decade: world.decade,
    text,
    kind,
  });
  if (world.events.length > 80) world.events.length = 80;
}

export function seasonOfMonth(month: number): WorldState['season'] {
  if (month <= 3) return 'spring';
  if (month <= 6) return 'summer';
  if (month <= 9) return 'autumn';
  return 'winter';
}

export function rollWeather(seed: number, decade: number, season: WorldState['season']): WorldState['weather'] {
  const rates = { spring: 0.25, summer: 0.35, autumn: 0.2, winter: 0.1 };
  const t = ((seed * 1103515245 + decade * 12345) >>> 0) / 0xffffffff;
  return t < rates[season] ? 'rain' : 'clear';
}

function takeFromPool(pool: TroopPool, troops: Partial<Record<TroopType, number>>): FormationSlot[] {
  const slots: FormationSlot[] = [];
  const assign: { slot: FormationSlot['slot']; troop: TroopType; want: number }[] = [
    { slot: 'vanguard', troop: 'infantry', want: troops.infantry ?? 0 },
    { slot: 'left', troop: 'spear', want: troops.spear ?? 0 },
    { slot: 'right', troop: 'cavalry', want: troops.cavalry ?? 0 },
    { slot: 'rear', troop: 'archer', want: troops.archer ?? 0 },
    { slot: 'center', troop: 'siege', want: troops.siege ?? 0 },
  ];
  for (const a of assign) {
    const have = pool[a.troop];
    const take = Math.min(have, a.want);
    pool[a.troop] -= take;
    if (take > 0 || a.slot === 'vanguard') {
      slots.push({ slot: a.slot, troop: a.troop, men: take, wounded: 0 });
    }
  }
  // Ensure all five slots exist for formation logic
  for (const id of ['vanguard', 'left', 'right', 'center', 'rear'] as const) {
    if (!slots.find((s) => s.slot === id)) {
      slots.push({ slot: id, troop: 'infantry', men: 0, wounded: 0 });
    }
  }
  return slots;
}

export function executeSortie(world: WorldState, order: SortieOrder): string | null {
  const city = world.cities.find((c) => c.id === order.cityId);
  if (!city) return '城池不存在';
  const general = world.officers.find((o) => o.id === order.generalId);
  if (!general || general.cityId !== city.id || general.armyId) return '主将不可用';
  const person = world.people[general.personId];
  if (!person) return '人物缺失';

  const total = Object.values(order.troops).reduce((a, b) => a + (b ?? 0), 0);
  if (total <= 0) return '未分配兵力';
  if (total > leadCap(person.stats.lead)) return '超过主将带兵上限';
  if (order.food <= 0) return '未携带军粮';

  const slots = takeFromPool(city.pool, order.troops);
  if (slots.every((s) => s.men <= 0)) return '兵种池不足';

  city.food -= order.food;
  const armyId = `army_${world.decade}_${world.armies.length + 1}_${general.id}`;
  const troops = slots.map((s) => s.troop);
  const path =
    findPath(
      world.map,
      city.hex,
      order.target,
      troops,
      world.weather === 'rain',
    ) ?? [city.hex, order.target];

  // Place army on an adjacent free hex if city hex occupied conceptually
  const spawn =
    neighborsFree(world, city.hex) ??
    path[1] ??
    city.hex;

  const army: Army = {
    id: armyId,
    factionId: city.factionId,
    hex: spawn,
    payCityId: city.id,
    formation: order.formation,
    slots,
    generalId: order.generalId,
    strategistId: order.strategistId,
    lieutenantIds: order.lieutenantIds.slice(0, 3),
    retinueIds: order.retinueIds,
    training: city.training,
    morale: city.morale,
    fatigue: 0,
    food: order.food,
    engines: { ram: 0, tower: 0, catapult: 0 },
    moveLeft: movePointsFor(troops),
    tacticCooldown: 0,
    hungryDays: 0,
    ambush: false,
    status: 'field',
    path,
    pathIndex: 0,
  };
  world.armies.push(army);

  const moveOfficer = (id: string) => {
    const o = world.officers.find((x) => x.id === id);
    if (!o) return;
    o.armyId = armyId;
    o.cityId = null;
    o.role =
      id === order.generalId
        ? 'general'
        : id === order.strategistId
          ? 'strategist'
          : order.lieutenantIds.includes(id)
            ? 'lieutenant'
            : 'retinue';
  };
  moveOfficer(order.generalId);
  if (order.strategistId) moveOfficer(order.strategistId);
  for (const id of order.lieutenantIds) moveOfficer(id);
  for (const id of order.retinueIds) moveOfficer(id);

  pushEvent(
    world,
    `${city.name}出征：${person.name}率 ${total} 人指向目标格 (${order.target.q},${order.target.r})。`,
    'info',
  );
  return null;
}

function neighborsFree(world: WorldState, hex: Hex): Hex | null {
  for (const n of [
    { q: hex.q + 1, r: hex.r },
    { q: hex.q - 1, r: hex.r },
    { q: hex.q, r: hex.r + 1 },
    { q: hex.q, r: hex.r - 1 },
    { q: hex.q + 1, r: hex.r - 1 },
    { q: hex.q - 1, r: hex.r + 1 },
  ]) {
    if (!world.map.hexes[hexKey(n)]) continue;
    if (world.armies.some((a) => a.status !== 'disbanded' && hexEq(a.hex, n))) continue;
    return n;
  }
  return null;
}

export function setMarch(world: WorldState, armyId: string, target: Hex): string | null {
  const army = world.armies.find((a) => a.id === armyId && a.status !== 'disbanded');
  if (!army) return '部队不存在';
  const troops = army.slots.map((s) => s.troop);
  const path = findPath(world.map, army.hex, target, troops, world.weather === 'rain');
  if (!path || path.length < 2) return '无可行军路线';
  army.path = path;
  army.pathIndex = 0;
  return null;
}

export function resolveDay(world: WorldState): void {
  if (world.phase === 'ended') return;
  world.phase = 'resolving';
  world.dayInDecade += 1;

  // Supply
  for (const army of world.armies.filter((a) => a.status !== 'disbanded')) {
    const need = dailyFoodNeed(armyMen(army), armyWounded(army), true);
    const paid = Math.min(army.food, need);
    army.food -= paid;
    const hunger = need <= 0 ? 0 : 1 - paid / need;
    if (hunger > 0) {
      army.hungryDays += 1;
      army.morale = Math.max(0, army.morale - Math.ceil(12 * hunger));
    } else army.hungryDays = 0;
    if (army.hungryDays >= 2) {
      army.status = 'retreating';
      pushEvent(world, `一支部队因缺粮开始回撤。`, 'info');
    }
  }

  // Movement
  for (const army of world.armies.filter((a) => a.status === 'field' || a.status === 'retreating')) {
    const troops = army.slots.filter((s) => s.men > 0).map((s) => s.troop);
    army.moveLeft = movePointsFor(troops) + (army.fatigue >= 70 ? -1 : 0);
    if (army.formation === 'guard') army.moveLeft = Math.max(1, army.moveLeft - 1);

    while (army.moveLeft > 0 && army.pathIndex < army.path.length - 1) {
      const next = army.path[army.pathIndex + 1]!;
      const blocker = world.armies.find(
        (o) =>
          o.id !== army.id &&
          o.status !== 'disbanded' &&
          hexEq(o.hex, next),
      );
      if (blocker) {
        if (blocker.factionId !== army.factionId) {
          fight(world, army, blocker);
          army.moveLeft = 0;
        }
        break;
      }
      army.hex = next;
      army.pathIndex += 1;
      army.moveLeft -= 1;
      army.fatigue = Math.min(100, army.fatigue + 4);

      // City contact
      const city = world.cities.find((c) => hexEq(c.hex, army.hex));
      if (city && city.factionId !== army.factionId) {
        fightCity(world, army, city);
        army.moveLeft = 0;
      } else if (city && city.factionId === army.factionId) {
        tryEnterCity(world, army, city);
      }
    }
  }

  // Adjacent battles for armies that didn't move into each other
  const active = world.armies.filter((a) => a.status !== 'disbanded');
  for (let i = 0; i < active.length; i++) {
    for (let j = i + 1; j < active.length; j++) {
      const a = active[i]!;
      const b = active[j]!;
      if (a.factionId === b.factionId) continue;
      if (hexDistance(a.hex, b.hex) === 1) {
        fight(world, a, b);
      }
    }
  }

  // Adjacent siege
  for (const army of active) {
    for (const city of world.cities) {
      if (city.factionId === army.factionId) continue;
      if (hexDistance(army.hex, city.hex) === 1) {
        fightCity(world, army, city);
      }
    }
  }

  checkVictory(world);

  if (world.dayInDecade >= 10) {
    endDecade(world);
  }
}

function fight(world: WorldState, a: Army, b: Army): void {
  const strikeAB = resolvePairStrike({
    attacker: a,
    defender: b,
    attackerTerrain: terrainAt(world.map, a.hex),
    defenderTerrain: terrainAt(world.map, b.hex),
    weather: world.weather,
    riverCrossing: false,
    landingPenalty: false,
    ambushSuccess: a.ambush,
    sideAttack: false,
    rearAttack: a.ambush,
    people: world.people,
    officers: world.officers,
  });
  const strikeBA = resolvePairStrike({
    attacker: b,
    defender: a,
    attackerTerrain: terrainAt(world.map, b.hex),
    defenderTerrain: terrainAt(world.map, a.hex),
    weather: world.weather,
    riverCrossing: false,
    landingPenalty: false,
    ambushSuccess: false,
    sideAttack: false,
    rearAttack: false,
    people: world.people,
    officers: world.officers,
  });
  a.ambush = false;
  a.fatigue = Math.min(100, a.fatigue + 8);
  b.fatigue = Math.min(100, b.fatigue + 8);
  a.morale = Math.max(
    0,
    a.morale - Math.ceil((60 * strikeBA.appliedLoss) / Math.max(1, armyMen(a) + strikeBA.appliedLoss)),
  );
  b.morale = Math.max(
    0,
    b.morale - Math.ceil((60 * strikeAB.appliedLoss) / Math.max(1, armyMen(b) + strikeAB.appliedLoss)),
  );
  pushEvent(
    world,
    `野战：${strikeAB.notes.join('；')} ‖ ${strikeBA.notes.join('；')}`,
    'battle',
  );
  cleanupArmy(world, a);
  cleanupArmy(world, b);
}

function fightCity(world: WorldState, army: Army, city: City): void {
  const strike = resolvePairStrike({
    attacker: army,
    defender: 'city',
    city,
    attackerTerrain: terrainAt(world.map, army.hex),
    defenderTerrain: 'city',
    weather: world.weather,
    riverCrossing: false,
    landingPenalty: false,
    ambushSuccess: false,
    sideAttack: false,
    rearAttack: false,
    people: world.people,
    officers: world.officers,
  });
  army.fatigue = Math.min(100, army.fatigue + 8);
  pushEvent(world, `攻打${city.name}：${strike.notes.join('；')}`, 'battle');

  if (city.wall <= 0 && poolTotal(city.pool) <= 0) {
    captureCity(world, city, army);
  }
}

function captureCity(world: WorldState, city: City, army: Army): void {
  const old = city.factionId;
  city.factionId = army.factionId;
  city.loyalty = Math.max(0, city.loyalty - 15);
  city.agri = Math.max(0, city.agri - 5);
  city.commerce = Math.max(0, city.commerce - 5);
  city.gold = floor(city.gold * 0.8);
  city.food = floor(city.food * 0.8);
  city.pool = emptyPool();
  // Transfer some troops in
  const movable = Math.min(armyMen(army), Math.max(500, floor(armyMen(army) * 0.2)));
  transferIntoCity(army, city, movable);
  pushEvent(world, `${city.name}易主！原属 ${old}，现归 ${army.factionId}。`, 'battle');
  checkVictory(world);
}

function transferIntoCity(army: Army, city: City, men: number): void {
  let remain = men;
  for (const slot of army.slots) {
    if (remain <= 0) break;
    const take = Math.min(slot.men, remain);
    slot.men -= take;
    city.pool[slot.troop] += take;
    remain -= take;
  }
  if (armyMen(army) <= 0) army.status = 'disbanded';
}

function tryEnterCity(world: WorldState, army: Army, city: City): void {
  const incoming = armyMen(army) + armyWounded(army);
  if (poolTotal(city.pool) + incoming > cityCapacity(city.tier)) {
    army.status = 'camp';
    pushEvent(world, `${city.name}兵位不足，部队在城外扎营。`, 'info');
    return;
  }
  for (const slot of army.slots) {
    city.pool[slot.troop] += slot.men;
    const wKey = (
      {
        cavalry: 'woundedCavalry',
        infantry: 'woundedInfantry',
        spear: 'woundedSpear',
        archer: 'woundedArcher',
        siege: 'woundedSiege',
      } as const
    )[slot.troop];
    city.pool[wKey] += slot.wounded;
  }
  city.food += army.food;
  for (const o of world.officers.filter((x) => x.armyId === army.id)) {
    o.armyId = null;
    o.cityId = city.id;
    o.role = 'idle';
  }
  army.status = 'disbanded';
  pushEvent(world, `部队整编入${city.name}，兵力退回兵种池。`, 'info');
}

function cleanupArmy(world: WorldState, army: Army): void {
  if (armyMen(army) <= 0) {
    for (const o of world.officers.filter((x) => x.armyId === army.id)) {
      o.capturedBy = 'battlefield';
      o.armyId = null;
    }
    army.status = 'disbanded';
  } else if (army.morale < 20 || armyMen(army) < 500) {
    army.status = 'retreating';
  }
}

function endDecade(world: WorldState): void {
  for (const city of world.cities) {
    const enemies = world.armies.filter(
      (a) =>
        a.status !== 'disbanded' &&
        a.factionId !== city.factionId &&
        hexDistance(a.hex, city.hex) === 1,
    );
    const friends = world.armies.filter(
      (a) =>
        a.status !== 'disbanded' &&
        a.factionId === city.factionId &&
        hexDistance(a.hex, city.hex) === 1,
    );
    const besieged = enemies.length >= 2 && friends.length === 0;
    settleCityDecade(world, city, besieged);
  }

  world.decade += 1;
  world.dayInDecade = 0;
  // calendar: 3 decades per month
  if ((world.decade - 1) % 3 === 0 && world.decade > 1) {
    world.month += 1;
    if (world.month > 12) {
      world.month = 1;
      world.year += 1;
    }
  }
  world.season = seasonOfMonth(world.month);
  world.weather = rollWeather(world.seed, world.decade, world.season);
  world.phase = 'planning';
  pushEvent(
    world,
    `第 ${world.decade} 旬开始。天气：${world.weather === 'rain' ? '雨' : '晴'}。`,
    'system',
  );

  if (world.decade > 36) {
    scoreDraw(world);
  }
  checkVictory(world);
}

function checkVictory(world: WorldState): void {
  const owners = new Set(world.cities.map((c) => c.factionId));
  if (owners.size === 1) {
    const id = [...owners][0]!;
    world.winnerId = id;
    world.phase = 'ended';
    const player = world.factions.find((f) => f.isPlayer);
    world.result = player && player.id === id ? 'victory' : 'defeat';
    pushEvent(world, `势力 ${id} 统一江汉。`, 'system');
  } else if (owners.size === 0) {
    world.phase = 'ended';
    world.result = 'draw';
  }
}

function scoreDraw(world: WorldState): void {
  const scores = world.factions.map((f) => {
    const cities = world.cities.filter((c) => c.factionId === f.id);
    const pop = cities.reduce((n, c) => n + c.population, 0);
    const men = cities.reduce((n, c) => n + poolTotal(c.pool), 0);
    return { id: f.id, cities: cities.length, pop, men };
  });
  scores.sort((a, b) => b.cities - a.cities || b.pop - a.pop || b.men - a.men);
  if (
    scores[0] &&
    scores[1] &&
    scores[0].cities === scores[1].cities &&
    scores[0].pop === scores[1].pop &&
    scores[0].men === scores[1].men
  ) {
    world.result = 'draw';
  } else {
    world.winnerId = scores[0]?.id ?? null;
    const player = world.factions.find((f) => f.isPlayer);
    world.result =
      player && player.id === world.winnerId ? 'victory' : 'defeat';
  }
  world.phase = 'ended';
  pushEvent(world, '剧本期限已至，按城池、人口、兵力结算。', 'system');
}

function floor(n: number): number {
  return Math.floor(n);
}

export function lockAndResolveDecade(
  world: WorldState,
  orders: PlayerOrder[],
): void {
  if (world.phase !== 'planning' || world.result !== 'ongoing') return;
  for (const order of orders) {
    if (order.type === 'sortie') {
      const err = executeSortie(world, order);
      if (err) pushEvent(world, `出征失败：${err}`, 'system');
    } else if (order.type === 'march') {
      const army = world.armies.find((a) => a.id === order.armyId);
      if (army) {
        army.path = order.path;
        army.pathIndex = 0;
      }
    }
  }
  for (let i = 0; i < 10; i++) {
    if (world.result !== 'ongoing') break;
    resolveDay(world);
  }
}
