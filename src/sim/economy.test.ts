import { describe, expect, it } from 'vitest';
import { grainIncome, governFactor, loyaltyFactor, taxIncome } from './economy';
import { emptyPool } from './stats';
import type { City } from './types';

function city(): City {
  return {
    id: 'xiangyang',
    name: '襄阳',
    hex: { q: 0, r: 0 },
    factionId: 'liu',
    tier: 'prefecture',
    population: 100000,
    agri: 70,
    commerce: 60,
    loyalty: 80,
    gold: 3000,
    food: 6000,
    wall: 1000,
    wallMax: 1000,
    training: 70,
    morale: 70,
    pool: { ...emptyPool(), infantry: 10000 },
    engines: { ram: 0, tower: 0, catapult: 0 },
    governorId: null,
    workshop: false,
  };
}

describe('economy anchors', () => {
  it('matches baseline spring tax and grain with govern 80', () => {
    const c = city();
    expect(loyaltyFactor(80)).toBeCloseTo(1.0);
    expect(governFactor(80)).toBeCloseTo(1.0);
    expect(taxIncome(c, 80, 1)).toBe(700);
    expect(grainIncome(c, 80, 'spring', 1)).toBe(1280);
  });
});
