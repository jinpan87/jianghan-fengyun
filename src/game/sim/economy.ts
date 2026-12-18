import { ceil, clamp, floor, truncTowardZero } from './math';
import { cityCapacity, poolFighting, poolTotal, postScore } from './stats';
import type {
  City,
  Officer,
  PersonDef,
  Season,
  TroopPool,
  WorldState,
} from './types';

export function loyaltyFactor(h: number): number {
  return 0.6 + 0.005 * h;
}

export function governFactor(governScore: number): number {
  return 0.84 + 0.002 * governScore;
}

export function seasonGrain(season: Season): number {
  switch (season) {
    case 'spring':
      return 0.8;
    case 'summer':
      return 1.0;
    case 'autumn':
      return 1.5;
    case 'winter':
      return 0.7;
  }
}

export function taxIncome(
  city: City,
  govern: number,
  trade = 1,
): number {
  return floor(
    (200 + city.population / 500 + 5 * city.commerce) *
      loyaltyFactor(city.loyalty) *
      governFactor(govern) *
      trade,
  );
}

export function grainIncome(
  city: City,
  govern: number,
  season: Season,
  trade = 1,
): number {
  return floor(
    (400 + city.population / 200 + 10 * city.agri) *
      loyaltyFactor(city.loyalty) *
      governFactor(govern) *
      seasonGrain(season) *
      trade,
  );
}

export function payroll(city: City, officerCount: number): number {
  const troops = poolTotal(city.pool);
  return ceil(troops / 100) + 20 * officerCount;
}

export function developAgri(city: City, e: number, specialty = 0): number {
  const cap = city.tier === 'small' ? 70 : city.tier === 'province' ? 100 : 85;
  const gain = floor((2 + e / 15) * (1 - 0.6 * (city.agri / cap)) * (1 + specialty));
  city.agri = Math.min(cap, city.agri + gain);
  return gain;
}

export function developCommerce(city: City, e: number, specialty = 0): number {
  const cap = city.tier === 'small' ? 70 : city.tier === 'province' ? 100 : 85;
  const gain = floor(
    (2 + e / 15) * (1 - 0.6 * (city.commerce / cap)) * (1 + specialty),
  );
  city.commerce = Math.min(cap, city.commerce + gain);
  return gain;
}

export function pacify(city: City, e: number): number {
  const gain = floor(3 + e / 12);
  city.loyalty = clamp(0, 100, city.loyalty + gain);
  return gain;
}

export function recruit(
  city: City,
  e: number,
  request: number,
  troop: keyof Pick<
    TroopPool,
    'cavalry' | 'infantry' | 'spear' | 'archer' | 'siege'
  > = 'infantry',
): { men: number; gold: number; food: number } {
  if (city.loyalty < 40) return { men: 0, gold: 0, food: 0 };
  const room = cityCapacity(city.tier) - poolTotal(city.pool);
  const capByE = 500 + 15 * e;
  const capByPop = floor(city.population * 0.02);
  const usable = Math.max(0, city.population - 20000);
  let men = Math.min(request, capByE, capByPop, usable, room);
  men = floor(men / 100) * 100;
  if (men <= 0) return { men: 0, gold: 0, food: 0 };
  const gold = (men / 100) * 15;
  const food = (men / 100) * 20;
  if (city.gold < gold || city.food < food) {
    const afford = floor(
      Math.min(city.gold / 15, city.food / 20) / 1,
    ) * 100;
    men = Math.min(men, afford);
  }
  if (men <= 0) return { men: 0, gold: 0, food: 0 };
  const g = (men / 100) * 15;
  const f = (men / 100) * 20;
  city.gold -= g;
  city.food -= f;
  city.population -= men;
  city.loyalty = Math.max(0, city.loyalty - Math.max(1, ceil(men / 500)));
  const old = poolFighting(city.pool);
  city.pool[troop] += men;
  city.training = floor((old * city.training + men * 30) / (old + men));
  city.morale = floor((old * city.morale + men * 55) / (old + men));
  return { men, gold: g, food: f };
}

export function drill(city: City, e: number, specialty = 0): number {
  const gain = floor(
    (5 + e / 8) * (1 - 0.7 * (city.training / 100)) * (1 + specialty),
  );
  city.training = clamp(0, 100, city.training + gain);
  city.morale = clamp(0, 100, city.morale + 3);
  return gain;
}

export function repairWall(city: City, e: number): number {
  const gain = floor(60 + 2 * e);
  city.wall = Math.min(city.wallMax, city.wall + gain);
  return gain;
}

export function settleCityDecade(
  world: WorldState,
  city: City,
  besieged: boolean,
): void {
  const governor = city.governorId
    ? world.officers.find((o) => o.id === city.governorId)
    : null;
  const person = governor ? world.people[governor.personId] : null;
  const govern = person ? postScore('govern', person.stats) : 40;
  const officersHere = world.officers.filter(
    (o) => o.cityId === city.id && !o.armyId && !o.capturedBy,
  ).length;
  const trade = city.factionId === '' ? 0 : besieged ? 0.6 : 1;
  const tax = taxIncome(city, govern, trade);
  const grain = grainIncome(city, govern, world.season, trade);
  city.gold += tax;
  city.food += grain;
  const pay = payroll(city, officersHere);
  if (city.gold >= pay) city.gold -= pay;
  else {
    const short = (pay - city.gold) / pay;
    city.gold = 0;
    city.morale = Math.max(0, city.morale - ceil(12 * short));
  }

  if (!besieged) {
    const popDelta = truncTowardZero(
      (city.population * (city.loyalty - 60)) / 20000,
    );
    city.population = Math.max(1000, city.population + Math.max(0, popDelta));
    const maintain = truncTowardZero((govern - 60) / 20);
    city.loyalty = clamp(0, 100, city.loyalty + maintain);
  } else {
    city.loyalty = clamp(0, 100, city.loyalty - 3);
  }

  // heal 25% of wounded present at decade start approx: heal current wounded
  healPool(city, 0.25);
}

function healPool(city: City, rate: number): void {
  const room = cityCapacity(city.tier) - poolFighting(city.pool);
  let budget = room;
  const pairs: [keyof TroopPool, keyof TroopPool][] = [
    ['woundedCavalry', 'cavalry'],
    ['woundedInfantry', 'infantry'],
    ['woundedSpear', 'spear'],
    ['woundedArcher', 'archer'],
    ['woundedSiege', 'siege'],
  ];
  for (const [w, a] of pairs) {
    if (budget <= 0) break;
    const heal = Math.min(floor((city.pool[w] as number) * rate), budget);
    (city.pool[w] as number) -= heal;
    (city.pool[a] as number) += heal;
    budget -= heal;
  }
}

export function personOf(
  world: WorldState,
  officer: Officer | undefined,
): PersonDef | null {
  if (!officer) return null;
  return world.people[officer.personId] ?? null;
}
