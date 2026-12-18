import { clamp, floor } from './math';
import {
  APTITUDE_BONUS,
  FORMATION_MOD,
  TERRAIN_DEF,
  TERRAIN_TROOP_ATK,
  TROOP_ATK,
  TROOP_DEF,
  armyMen,
  baseAttack,
  baseDefense,
  counterMultiplier,
  effectiveStats,
  findPerson,
  publicState,
  specialtyBonus,
} from './stats';
import type {
  Army,
  City,
  FormationSlot,
  Officer,
  PersonDef,
  StrikeResult,
  Terrain,
  TroopType,
  Weather,
  WorldState,
} from './types';

export interface CombatContext {
  attacker: Army;
  defender: Army | 'city';
  city?: City;
  attackerTerrain: Terrain;
  defenderTerrain: Terrain;
  weather: Weather;
  riverCrossing: boolean;
  landingPenalty: boolean;
  ambushSuccess: boolean;
  sideAttack: boolean;
  rearAttack: boolean;
  people: Record<string, PersonDef>;
  officers: Officer[];
}

function combatFive(
  army: Army,
  people: Record<string, PersonDef>,
  officers: Officer[],
) {
  const general = findPerson(people, officers, army.generalId);
  if (!general) {
    return {
      lead: 40,
      war: 40,
      intel: 40,
      pol: 40,
      cha: 40,
      strategyPenalty: -10,
    };
  }
  const strategist = army.strategistId
    ? findPerson(people, officers, army.strategistId)
    : null;
  const lieutenants = army.lieutenantIds
    .map((id) => findPerson(people, officers, id))
    .filter((p): p is PersonDef => !!p);
  return effectiveStats(general, strategist, lieutenants);
}

export function slotAtkDef(
  army: Army,
  slot: FormationSlot,
  ctx: {
    terrain: Terrain;
    weather: Weather;
    hungerRate: number;
    asAttacker: boolean;
    melee: boolean;
    vsTroop: TroopType;
    wallRatio?: number;
    fortBonus?: number;
    riverCrossing?: boolean;
    landingPenalty?: boolean;
    ambushSuccess?: boolean;
    sideAttack?: boolean;
    rearAttack?: boolean;
    people: Record<string, PersonDef>;
    officers: Officer[];
  },
): { atk: number; def: number } {
  const five = combatFive(army, ctx.people, ctx.officers);
  const a0 = baseAttack(five.lead, five.war, army.training);
  const d0 = baseDefense(five.lead, army.training, five.intel);
  const s = publicState(army.morale, army.fatigue, ctx.hungerRate);
  const form = FORMATION_MOD[army.formation];
  const apt = APTITUDE_BONUS[
    findPerson(ctx.people, ctx.officers, army.generalId)?.aptitudes[
      slot.troop === 'siege' ? 'infantry' : slot.troop
    ] ?? 'A'
  ];
  const troopAtk =
    TROOP_ATK[slot.troop] * (slot.troop === 'archer' && ctx.melee ? 0.5 : 1);
  const troopDef = TROOP_DEF[slot.troop];
  const terrainTroop = TERRAIN_TROOP_ATK[ctx.terrain]?.[slot.troop] ?? 0;
  const terrainDef =
    ctx.wallRatio !== undefined
      ? 0.5 * ctx.wallRatio
      : (TERRAIN_DEF[ctx.terrain] ?? 0) + (ctx.fortBonus ?? 0);
  const counter = ctx.asAttacker
    ? counterMultiplier(slot.troop, ctx.vsTroop, ctx.melee)
    : 1;
  const weatherMod =
    ctx.weather === 'rain' && slot.troop === 'archer' && !ctx.melee ? -0.1 : 0;
  let atkExtra =
    apt +
    form.atk +
    terrainTroop +
    (counter - 1) +
    weatherMod +
    (ctx.riverCrossing ? -0.25 : 0) +
    (ctx.landingPenalty ? -0.2 : 0) +
    (ctx.ambushSuccess && ctx.asAttacker ? 0.25 : 0);
  if (ctx.sideAttack && army.formation === 'crane' && ctx.asAttacker) {
    atkExtra += 0.1;
  }
  if (ctx.rearAttack && ctx.asAttacker) atkExtra += 0.1;

  let defExtra =
    apt +
    form.def +
    terrainDef +
    (ctx.landingPenalty ? -0.1 : 0) +
    (ctx.ambushSuccess && !ctx.asAttacker ? -0.15 : 0);
  const general = findPerson(ctx.people, ctx.officers, army.generalId);
  if (general) {
    defExtra += specialtyBonus(general.specialty, 'defend');
  }
  if (ctx.rearAttack && army.formation === 'crane' && !ctx.asAttacker) {
    // frontal hit on crane is worse; rear/side already handled separately
  }
  if (!ctx.asAttacker && ctx.sideAttack === false && army.formation === 'crane') {
    defExtra -= 0.08;
  }

  const atk =
    a0 *
    troopAtk *
    s *
    clamp(0.5, 1.6, 1 + atkExtra);
  const def =
    d0 *
    troopDef *
    s *
    clamp(0.6, 1.8, 1 + defExtra);
  return { atk, def };
}

export function pickContactSlot(
  army: Army,
  approach: 'front' | 'left' | 'right' | 'rear',
): FormationSlot | null {
  const order: FormationSlot['slot'][] =
    approach === 'front'
      ? ['vanguard', 'center', 'rear']
      : approach === 'rear'
        ? ['rear', 'center', 'vanguard']
        : approach === 'left'
          ? ['left', 'center', 'rear']
          : ['right', 'center', 'rear'];
  for (const id of order) {
    const slot = army.slots.find((s) => s.slot === id && s.men > 0);
    if (slot) return slot;
  }
  return army.slots.find((s) => s.men > 0) ?? null;
}

export function rawLoss(
  attackerMen: number,
  atk: number,
  def: number,
  cover: number,
): number {
  return 0.05 * attackerMen * clamp(0.5, 1.6, atk / Math.max(def, 1)) * cover;
}

export function applyLosses(
  targetMen: number,
  raw: number,
): { applied: number; wounded: number; killed: number } {
  const cap = Math.ceil(targetMen * 0.35);
  const applied = Math.min(floor(raw), cap, targetMen);
  const wounded = floor(applied * 0.4);
  return { applied, wounded, killed: applied - wounded };
}

export function resolvePairStrike(ctx: CombatContext): StrikeResult {
  const notes: string[] = [];
  const approach = ctx.rearAttack
    ? 'rear'
    : ctx.sideAttack
      ? 'left'
      : 'front';

  if (ctx.defender === 'city' && ctx.city) {
    return resolveSiegeStrike(ctx, notes);
  }

  const defArmy = ctx.defender as Army;
  const atkSlot =
    pickContactSlot(ctx.attacker, 'front') ??
    ctx.attacker.slots.find((s) => s.men > 0);
  const defSlot = pickContactSlot(defArmy, approach);
  if (!atkSlot || !defSlot) {
    return {
      attackerId: ctx.attacker.id,
      defenderId: defArmy.id,
      rawLoss: 0,
      appliedLoss: 0,
      wounded: 0,
      wallDamage: 0,
      notes: ['无可战阵位'],
    };
  }

  // Adjacent contact forces archer melee unless ambush opening volley.
  const archerMelee = atkSlot.troop === 'archer' && !ctx.ambushSuccess;

  const atkStats = slotAtkDef(ctx.attacker, atkSlot, {
    terrain: ctx.attackerTerrain,
    weather: ctx.weather,
    hungerRate: 0,
    asAttacker: true,
    melee: atkSlot.troop === 'archer' ? archerMelee : true,
    vsTroop: defSlot.troop,
    riverCrossing: ctx.riverCrossing,
    landingPenalty: ctx.landingPenalty,
    ambushSuccess: ctx.ambushSuccess,
    sideAttack: ctx.sideAttack,
    rearAttack: ctx.rearAttack,
    people: ctx.people,
    officers: ctx.officers,
  });
  const defStats = slotAtkDef(defArmy, defSlot, {
    terrain: ctx.defenderTerrain,
    weather: ctx.weather,
    hungerRate: 0,
    asAttacker: false,
    melee: true,
    vsTroop: atkSlot.troop,
    ambushSuccess: ctx.ambushSuccess,
    sideAttack: ctx.sideAttack,
    rearAttack: ctx.rearAttack,
    people: ctx.people,
    officers: ctx.officers,
  });

  const raw = rawLoss(atkSlot.men, atkStats.atk, defStats.def, 1);
  const loss = applyLosses(defSlot.men, raw);
  defSlot.men -= loss.applied;
  defSlot.wounded += loss.wounded;
  notes.push(
    `${atkSlot.troop}→${defSlot.troop} Atk ${atkStats.atk.toFixed(1)} / Def ${defStats.def.toFixed(1)} 减员 ${loss.applied}`,
  );

  return {
    attackerId: ctx.attacker.id,
    defenderId: defArmy.id,
    rawLoss: raw,
    appliedLoss: loss.applied,
    wounded: loss.wounded,
    wallDamage: 0,
    notes,
  };
}

function virtualCityArmy(city: City): Army {
  const pool = city.pool;
  const melee = [
    { troop: 'infantry' as const, n: pool.infantry },
    { troop: 'spear' as const, n: pool.spear },
    { troop: 'cavalry' as const, n: pool.cavalry },
  ].sort((a, b) => b.n - a.n);
  const slots: FormationSlot[] = [
    {
      slot: 'vanguard',
      troop: melee[0]?.n ? melee[0].troop : 'infantry',
      men: melee[0]?.n ?? 0,
      wounded: 0,
    },
    {
      slot: 'left',
      troop: melee[1]?.n ? melee[1].troop : 'spear',
      men: melee[1]?.n ?? 0,
      wounded: 0,
    },
    {
      slot: 'right',
      troop: melee[2]?.n ? melee[2].troop : 'cavalry',
      men: melee[2]?.n ?? 0,
      wounded: 0,
    },
    {
      slot: 'center',
      troop: 'infantry',
      men: 0,
      wounded: 0,
    },
    {
      slot: 'rear',
      troop: 'archer',
      men: pool.archer,
      wounded: 0,
    },
  ];
  return {
    id: `city:${city.id}`,
    factionId: city.factionId,
    hex: city.hex,
    payCityId: city.id,
    formation: 'guard',
    slots,
    generalId: city.governorId ?? '',
    strategistId: null,
    lieutenantIds: [],
    retinueIds: [],
    training: city.training,
    morale: city.morale,
    fatigue: 0,
    food: city.food,
    engines: city.engines,
    moveLeft: 0,
    tacticCooldown: 0,
    hungryDays: 0,
    ambush: false,
    status: 'field',
    path: [],
    pathIndex: 0,
  };
}

function resolveSiegeStrike(ctx: CombatContext, notes: string[]): StrikeResult {
  const city = ctx.city!;
  const wallRatio = city.wall / Math.max(city.wallMax, 1);
  const cover = 1 - 0.65 * wallRatio;
  const garrison = virtualCityArmy(city);
  // Inject governor stats via a synthetic officer if needed
  const atkSlot =
    pickContactSlot(ctx.attacker, 'front') ??
    ctx.attacker.slots.find((s) => s.men > 0);
  if (!atkSlot) {
    return {
      attackerId: ctx.attacker.id,
      defenderId: city.id,
      rawLoss: 0,
      appliedLoss: 0,
      wounded: 0,
      wallDamage: 0,
      notes: ['无可攻城部队'],
    };
  }

  const defSlot = pickContactSlot(garrison, 'front') ?? garrison.slots[0]!;
  const five = combatFive(ctx.attacker, ctx.people, ctx.officers);
  const atkStats = slotAtkDef(ctx.attacker, atkSlot, {
    terrain: ctx.attackerTerrain,
    weather: ctx.weather,
    hungerRate: 0,
    asAttacker: true,
    melee: true,
    vsTroop: defSlot.troop,
    riverCrossing: ctx.riverCrossing,
    landingPenalty: ctx.landingPenalty,
    people: ctx.people,
    officers: ctx.officers,
  });
  const defStats = slotAtkDef(garrison, defSlot, {
    terrain: 'city',
    weather: ctx.weather,
    hungerRate: 0,
    asAttacker: false,
    melee: true,
    vsTroop: atkSlot.troop,
    wallRatio,
    people: ctx.people,
    officers: ctx.officers,
  });

  const raw = rawLoss(atkSlot.men, atkStats.atk, defStats.def, cover);
  const fighting = armyMen(garrison);
  const loss = applyLosses(fighting, raw);

  // Apply to city pool proportionally from vanguard troop type first
  deductFromPool(city, defSlot.troop, loss.applied, loss.wounded);

  const wallDamage = wallDamageFor(ctx.attacker, atkSlot, five.lead, 1);
  city.wall = Math.max(0, city.wall - wallDamage);
  notes.push(
    `攻城 掩护 ${cover.toFixed(2)} 减员 ${loss.applied} 墙损 ${wallDamage}`,
  );

  return {
    attackerId: ctx.attacker.id,
    defenderId: city.id,
    rawLoss: raw,
    appliedLoss: loss.applied,
    wounded: loss.wounded,
    wallDamage,
    notes,
  };
}

function deductFromPool(
  city: City,
  preferred: TroopType,
  applied: number,
  wounded: number,
): void {
  const order: TroopType[] = [
    preferred,
    'infantry',
    'spear',
    'cavalry',
    'archer',
    'siege',
  ];
  let remain = applied;
  let woundLeft = wounded;
  for (const t of order) {
    if (remain <= 0) break;
    const key = t as keyof typeof city.pool;
    const have = city.pool[key] as number;
    const take = Math.min(have, remain);
    (city.pool[key] as number) -= take;
    remain -= take;
    const wKey = (
      {
        cavalry: 'woundedCavalry',
        infantry: 'woundedInfantry',
        spear: 'woundedSpear',
        archer: 'woundedArcher',
        siege: 'woundedSiege',
      } as const
    )[t];
    const addW = Math.min(take, woundLeft);
    city.pool[wKey] += addW;
    woundLeft -= addW;
  }
}

export function wallDamageFor(
  army: Army,
  slot: FormationSlot,
  lead: number,
  s: number,
): number {
  const engines = army.engines;
  if (engines.catapult > 0 && slot.troop === 'siege') {
    return floor(40 * 2.5 * (0.55 + 0.005 * lead) * s) * engines.catapult;
  }
  if (engines.ram > 0 && slot.troop === 'siege') {
    return floor(40 * 2.0 * (0.55 + 0.005 * lead) * s) * engines.ram;
  }
  if (engines.tower > 0 && slot.troop === 'siege') {
    return floor(40 * 1.2 * (0.55 + 0.005 * lead) * s) * engines.tower;
  }
  const coeff =
    slot.troop === 'cavalry'
      ? 0.4
      : slot.troop === 'archer'
        ? 0.5
        : slot.troop === 'spear'
          ? 0.8
          : 1.0;
  return floor((slot.men / 100) * coeff * (0.55 + 0.005 * lead) * s);
}

/** Pure formula helpers for regression tests matching the design book. */
export function designBookStrike(opts: {
  men: number;
  atk: number;
  def: number;
  cover?: number;
}): number {
  return floor(
    rawLoss(opts.men, opts.atk, opts.def, opts.cover ?? 1),
  );
}

export function syncCityFromGarrison(world: WorldState, cityId: string): void {
  const city = world.cities.find((c) => c.id === cityId);
  if (!city) return;
  // no-op placeholder for future mirrored garrison entity
  void city;
}
