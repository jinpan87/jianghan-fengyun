import { clamp } from './math';
import type {
  AptitudeGrade,
  Army,
  FormationTemplate,
  Officer,
  PersonDef,
  Specialty,
  Stats5,
  TroopPool,
  TroopType,
} from './types';

export const APTITUDE_BONUS: Record<AptitudeGrade, number> = {
  S: 0.1,
  A: 0,
  B: -0.08,
  C: -0.16,
};

export const TROOP_ATK: Record<TroopType, number> = {
  cavalry: 1.1,
  infantry: 1.0,
  spear: 1.05,
  archer: 1.0,
  siege: 0.65,
};

export const TROOP_DEF: Record<TroopType, number> = {
  cavalry: 0.95,
  infantry: 1.1,
  spear: 1.0,
  archer: 0.8,
  siege: 0.7,
};

/** Rider>Infantry>Spear>Rider; archer separate. */
export function counterMultiplier(
  attacker: TroopType,
  defender: TroopType,
  melee: boolean,
): number {
  if (attacker === 'archer') return melee ? 0.5 : 1.0;
  if (defender === 'siege' || attacker === 'siege') return 1.0;
  if (attacker === 'cavalry' && defender === 'infantry') return 1.25;
  if (attacker === 'cavalry' && defender === 'spear') return 0.85;
  if (attacker === 'infantry' && defender === 'spear') return 1.25;
  if (attacker === 'infantry' && defender === 'cavalry') return 0.85;
  if (attacker === 'spear' && defender === 'cavalry') return 1.25;
  if (attacker === 'spear' && defender === 'infantry') return 0.85;
  return 1.0;
}

export const FORMATION_MOD: Record<
  FormationTemplate,
  { atk: number; def: number; move: number }
> = {
  balanced: { atk: 0, def: 0, move: 0 },
  wedge: { atk: 0.12, def: -0.1, move: 0 },
  guard: { atk: -0.1, def: 0.15, move: -1 },
  crane: { atk: 0, def: 0, move: 0 },
};

export const TERRAIN_TROOP_ATK: Record<string, Partial<Record<TroopType, number>>> = {
  plain: { cavalry: 0.15 },
  forest: { cavalry: -0.25, infantry: 0.1, spear: -0.05, archer: -0.15 },
  hill: { cavalry: -0.15, infantry: 0.05, spear: 0.05, archer: 0.15 },
  pass: { cavalry: -0.2, infantry: 0.1, spear: 0.15, archer: 0.1 },
  wetland: { cavalry: -0.35, infantry: -0.1, spear: -0.1, archer: -0.05 },
};

export const TERRAIN_DEF: Record<string, number> = {
  plain: 0,
  forest: 0.15,
  hill: 0.25,
  pass: 0.3,
  wetland: -0.1,
  city: 0,
  gate: 0.3,
  camp: 0,
  fort: 0.2,
  peak: 0,
  water: 0,
};

export const ENTER_COST: Record<string, number> = {
  plain: 2,
  forest: 3,
  hill: 3,
  pass: 4,
  wetland: 4,
  city: 2,
  gate: 3,
  camp: 2,
  fort: 2,
  peak: 99,
  water: 5,
};

export function emptyPool(): TroopPool {
  return {
    cavalry: 0,
    infantry: 0,
    spear: 0,
    archer: 0,
    siege: 0,
    woundedCavalry: 0,
    woundedInfantry: 0,
    woundedSpear: 0,
    woundedArcher: 0,
    woundedSiege: 0,
  };
}

export function poolTotal(pool: TroopPool): number {
  return (
    pool.cavalry +
    pool.infantry +
    pool.spear +
    pool.archer +
    pool.siege +
    pool.woundedCavalry +
    pool.woundedInfantry +
    pool.woundedSpear +
    pool.woundedArcher +
    pool.woundedSiege
  );
}

export function poolFighting(pool: TroopPool): number {
  return pool.cavalry + pool.infantry + pool.spear + pool.archer + pool.siege;
}

export function armyMen(army: Army): number {
  return army.slots.reduce((n, s) => n + s.men, 0);
}

export function armyWounded(army: Army): number {
  return army.slots.reduce((n, s) => n + s.wounded, 0);
}

export function leadCap(lead: number): number {
  return 4000 + 120 * lead;
}

export function effectiveStats(
  general: PersonDef,
  strategist: PersonDef | null,
  lieutenants: PersonDef[],
): Stats5 & { strategyPenalty: number } {
  const best = (key: keyof Stats5): number => {
    const g = general.stats[key];
    const m = Math.max(0, ...lieutenants.map((l) => l.stats[key] - g), 0);
    return g + 0.3 * m;
  };

  const strat = strategist ?? general;
  const strategyPenalty = strategist ? 0 : -10;
  const intelBase = strat.stats.intel;
  const intelBoost = Math.max(
    0,
    general.stats.intel - intelBase,
    ...lieutenants.map((l) => l.stats.intel - intelBase),
  );

  return {
    lead: best('lead'),
    war: best('war'),
    pol: best('pol'),
    cha: best('cha'),
    intel: intelBase + 0.3 * intelBoost,
    strategyPenalty,
  };
}

export function postScore(
  kind:
    | 'agri'
    | 'commerce'
    | 'pacify'
    | 'recruit'
    | 'drill'
    | 'repair'
    | 'scout'
    | 'govern',
  s: Stats5,
): number {
  switch (kind) {
    case 'agri':
      return 0.8 * s.pol + 0.2 * s.intel;
    case 'commerce':
      return 0.7 * s.pol + 0.3 * s.cha;
    case 'pacify':
      return 0.6 * s.cha + 0.4 * s.pol;
    case 'recruit':
      return 0.5 * s.cha + 0.3 * s.lead + 0.2 * s.war;
    case 'drill':
      return 0.6 * s.lead + 0.4 * s.war;
    case 'repair':
      return 0.7 * s.pol + 0.3 * s.intel;
    case 'scout':
      return 0.8 * s.intel + 0.2 * s.lead;
    case 'govern':
      return 0.7 * s.pol + 0.3 * s.cha;
  }
}

export function specialtyBonus(specialty: Specialty, kind: string): number {
  if (specialty === 'farmer' && kind === 'agri') return 0.1;
  if (specialty === 'merchant' && kind === 'commerce') return 0.1;
  if (specialty === 'drillmaster' && kind === 'drill') return 0.1;
  if (specialty === 'schemer' && kind === 'scheme') return 0.05;
  if (specialty === 'defender' && kind === 'defend') return 0.05;
  if (specialty === 'marcher' && kind === 'move') return 0.5;
  return 0;
}

export function publicState(
  morale: number,
  fatigue: number,
  hungerRate: number,
): number {
  return clamp(
    0.5,
    1.15,
    1 + 0.004 * (morale - 70) - 0.003 * fatigue - 0.3 * hungerRate,
  );
}

export function baseAttack(lead: number, war: number, training: number): number {
  return 50 + 0.5 * lead + 0.3 * war + 0.2 * training;
}

export function baseDefense(lead: number, training: number, intel: number): number {
  return 50 + 0.5 * lead + 0.3 * training + 0.2 * intel;
}

export function cityCapacity(tier: 'small' | 'prefecture' | 'province'): number {
  if (tier === 'small') return 12000;
  if (tier === 'province') return 40000;
  return 24000;
}

export function findPerson(
  people: Record<string, PersonDef>,
  officers: Officer[],
  officerId: string,
): PersonDef | null {
  const off = officers.find((o) => o.id === officerId);
  if (!off) return null;
  return people[off.personId] ?? null;
}

export function dailyFoodNeed(men: number, wounded: number, field: boolean): number {
  const base = Math.ceil((men + 0.5 * wounded) / 100);
  return field ? Math.ceil(base * 1.2) : base;
}
