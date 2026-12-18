import { describe, expect, it } from 'vitest';
import { applyLosses, designBookStrike, rawLoss, slotAtkDef } from './combat';
import { baseAttack, baseDefense, counterMultiplier, publicState } from './stats';
import type { Army, FormationSlot, PersonDef } from './types';

function sampleArmy(overrides: Partial<Army> = {}): Army {
  const slot = (slot: FormationSlot['slot'], troop: FormationSlot['troop'], men: number): FormationSlot => ({
    slot,
    troop,
    men,
    wounded: 0,
  });
  return {
    id: 'a1',
    factionId: 'liu',
    hex: { q: 0, r: 0 },
    payCityId: 'c1',
    formation: 'balanced',
    slots: [
      slot('vanguard', 'infantry', 8000),
      slot('left', 'spear', 0),
      slot('right', 'cavalry', 0),
      slot('center', 'siege', 0),
      slot('rear', 'archer', 0),
    ],
    generalId: 'g1',
    strategistId: null,
    lieutenantIds: [],
    retinueIds: [],
    training: 70,
    morale: 70,
    fatigue: 0,
    food: 1000,
    engines: { ram: 0, tower: 0, catapult: 0 },
    moveLeft: 4,
    tacticCooldown: 0,
    hungryDays: 0,
    ambush: false,
    status: 'field',
    path: [],
    pathIndex: 0,
    ...overrides,
  };
}

const general: PersonDef = {
  id: 'pg',
  name: '甲',
  stats: { lead: 90, war: 80, intel: 80, pol: 60, cha: 60 },
  ambition: 50,
  aptitudes: { cavalry: 'A', infantry: 'A', spear: 'A', archer: 'A' },
  specialty: 'none',
};

describe('design book combat anchors', () => {
  it('computes infantry base a/d', () => {
    expect(baseAttack(90, 80, 70)).toBe(133);
    expect(baseDefense(90, 70, 80)).toBe(132);
    expect(baseAttack(70, 70, 70)).toBe(120);
    expect(baseDefense(70, 70, 70)).toBe(120);
  });

  it('applies infantry coefficients for plain clash', () => {
    const s = publicState(70, 0, 0);
    expect(s).toBe(1);
    const atkA = 133 * 1.0 * s;
    const defB = 120 * 1.1 * s;
    const atkB = 120 * 1.0 * s;
    const defA = 132 * 1.1 * s;
    expect(designBookStrike({ men: 8000, atk: atkA, def: defB })).toBe(403);
    expect(designBookStrike({ men: 6000, atk: atkB, def: defA })).toBe(247);
  });

  it('applies step-over-spear counter', () => {
    const atk = 133 * 1.0 * counterMultiplier('infantry', 'spear', true);
    const def = 120 * 1.1;
    expect(designBookStrike({ men: 8000, atk, def })).toBe(503);
  });

  it('applies cavalry over infantry', () => {
    const atk = 133 * 1.1 * 1.25;
    const def = 120 * 1.1;
    // IEEE float: 133*1.1*1.25 略高于手算 182.875，下取整为 554
    expect(designBookStrike({ men: 8000, atk, def })).toBe(554);
  });

  it('applies hill defense', () => {
    const atk = 133;
    const def = 120 * 1.1 * 1.25;
    expect(designBookStrike({ men: 8000, atk, def })).toBe(322);
  });

  it('applies river + hill', () => {
    const atk = 133 * 0.75;
    const def = 120 * 1.1 * 1.25;
    expect(designBookStrike({ men: 8000, atk, def })).toBe(241);
  });

  it('applies full wall cover', () => {
    const atk = 133;
    const def = 120 * 1.1 * 1.5;
    const cover = 1 - 0.65 * 1;
    expect(designBookStrike({ men: 8000, atk, def, cover })).toBe(94);
  });

  it('caps daily loss at 35%', () => {
    const loss = applyLosses(1000, 900);
    expect(loss.applied).toBe(350);
    expect(loss.wounded).toBe(140);
  });

  it('builds slot atk through helpers', () => {
    const army = sampleArmy();
    const people = { pg: general };
    const officers = [
      {
        id: 'g1',
        personId: 'pg',
        factionId: 'liu',
        cityId: null,
        armyId: 'a1',
        role: 'general' as const,
        capturedBy: null,
      },
    ];
    const slot = army.slots[0]!;
    const { atk, def } = slotAtkDef(army, slot, {
      terrain: 'plain',
      weather: 'clear',
      hungerRate: 0,
      asAttacker: true,
      melee: true,
      vsTroop: 'infantry',
      people,
      officers,
    });
    expect(atk).toBeCloseTo(133, 0);
    expect(def).toBeCloseTo(145.2, 0);
  });

  it('raw loss matches 0.05 * men * ratio', () => {
    expect(rawLoss(8000, 133, 132, 1)).toBeCloseTo(403.03, 1);
  });
});
