package com.jianghan.fengyun.sim.battle;

import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.CombatStats;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.FormationSlot;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.Person;
import com.jianghan.fengyun.sim.officer.Stats5;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Terrain;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 单次出手公式（设计书第 6、7 节；数值与原型 combat.ts 一致）：
 * 减员 = 0.12 × 出手阵位可战兵 × 限(0.5, 1.6, 攻/防) × 掩护，单次最多打掉受击阵位 50%，其中 40% 转伤兵。
 */
public final class Combat {

    /** 守军与攻方在公式里的「军」：能力、训练、士气、疲劳、阵型。 */
    public record Fighter(Stats5 five, Person general, int training, int morale, int fatigue, Formation formation) {
    }

    /** 虚拟守城阵列的一个阵位。 */
    public record GarrisonSlot(SlotId slot, TroopType troop, int men) {
    }

    private static final Stats5 FALLBACK = new Stats5(40, 40, 40, 40, 40);

    private Combat() {
    }

    public static Fighter fighterOf(Campaign campaign, Army army) {
        Officer general = campaign.officer(army.generalId());
        Person strategist = army.strategistId() == null ? null : campaign.officer(army.strategistId()).person();
        List<Person> lieutenants = new ArrayList<>();
        for (String id : army.lieutenantIds()) {
            lieutenants.add(campaign.officer(id).person());
        }
        Stats5 five = CombatStats.effectiveStats(general.person(), strategist, lieutenants);
        return new Fighter(five, general.person(), army.training(), army.morale(), army.fatigue(), army.formation());
    }

    public static Fighter fighterOf(Campaign campaign, City city) {
        Person governor = campaign.governorOf(city).map(Officer::person).orElse(null);
        Stats5 five = governor == null ? FALLBACK : governor.stats();
        return new Fighter(five, governor, city.training(), city.morale(), 0, Formation.GUARD);
    }

    /** 攻防值。 */
    public record AtkDef(double atk, double def) {
    }

    public static AtkDef slotAtkDef(
        Fighter f, TroopType troop, Terrain terrain, boolean raining, boolean asAttacker, boolean melee,
        TroopType vsTroop, double wallRatio
    ) {
        double a0 = CombatStats.baseAttack(f.five().lead(), f.five().war(), f.training());
        double d0 = CombatStats.baseDefense(f.five().lead(), f.training(), f.five().intel());
        double s = CombatStats.publicState(f.morale(), f.fatigue(), 0);
        double apt = CombatStats.aptitudeBonus(f.general(), troop);
        double troopAtk = CombatStats.troopAtk(troop) * (troop == TroopType.ARCHER && melee ? 0.5 : 1.0);
        double troopDef = CombatStats.troopDef(troop);
        double terrainTroop = CombatStats.terrainTroopAtk(terrain, troop);
        double terrainDef = Double.isNaN(wallRatio) ? CombatStats.terrainDef(terrain) : 0.5 * wallRatio;
        double counter = asAttacker ? CombatStats.counter(troop, vsTroop, melee) : 1.0;
        double weather = raining && troop == TroopType.ARCHER && !melee ? -0.1 : 0.0;

        double atkExtra = apt + f.formation().atk() + terrainTroop + (counter - 1) + weather;
        double defExtra = apt + f.formation().def() + terrainDef + CombatStats.defendBonus(f.general());
        if (!asAttacker && f.formation() == Formation.CRANE) {
            defExtra -= 0.08;
        }
        double atk = a0 * troopAtk * s * CombatStats.clamp(0.5, 1.6, 1 + atkExtra);
        double def = d0 * troopDef * s * CombatStats.clamp(0.6, 1.8, 1 + defExtra);
        return new AtkDef(atk, def);
    }

    public static double rawLoss(int attackerMen, double atk, double def, double cover) {
        return 0.12 * attackerMen * CombatStats.clamp(0.5, 1.6, atk / Math.max(def, 1)) * cover;
    }

    /** 实际减员：不超过目标阵位 50%（上取整）与目标人数。 */
    public static int[] applyLosses(int targetMen, double raw) {
        int cap = (int) Math.ceil(targetMen * 0.50);
        int applied = Math.min(Math.min((int) Math.floor(raw), cap), targetMen);
        int wounded = (int) Math.floor(applied * 0.4);
        return new int[] {applied, wounded};
    }

    /** 接敌阵位优先级：正面前锋 > 中军 > 后军；找不到则取任意有兵的阵位。 */
    public static FormationSlot contactSlot(Army army) {
        for (SlotId id : new SlotId[] {SlotId.VANGUARD, SlotId.CENTER, SlotId.REAR}) {
            FormationSlot s = army.slot(id);
            if (s.men() > 0) {
                return s;
            }
        }
        for (FormationSlot s : army.slots()) {
            if (s.men() > 0) {
                return s;
            }
        }
        return null;
    }

    /** 野战出手：attacker 打 defender。会直接改动 defender 的阵位兵力。 */
    public static Strike fieldStrike(Campaign campaign, Army attacker, Army defender) {
        FormationSlot atkSlot = contactSlot(attacker);
        FormationSlot defSlot = contactSlot(defender);
        if (atkSlot == null || defSlot == null) {
            return Strike.NONE;
        }
        boolean rain = campaign.raining();
        Terrain atkT = campaign.map().terrainAt(attacker.hex());
        Terrain defT = campaign.map().terrainAt(defender.hex());
        if (attacker.embarked() || defender.embarked()
            || campaign.map().sailable(attacker.hex()) || campaign.map().sailable(defender.hex())) {
            atkT = Terrain.PLAIN;
            defT = Terrain.PLAIN;
        }
        // 相邻接战时弓兵只能近战
        AtkDef a = slotAtkDef(fighterOf(campaign, attacker), atkSlot.troop(), atkT, rain, true, true,
            defSlot.troop(), Double.NaN);
        AtkDef d = slotAtkDef(fighterOf(campaign, defender), defSlot.troop(), defT, rain, false, true,
            atkSlot.troop(), Double.NaN);
        BattleSkills.Mods am = BattleSkills.attackMods(campaign, attacker, atkSlot, defT, false);
        double defMul = BattleSkills.defenseMul(campaign, defender, defSlot);
        BattleSkills.afterStrike(campaign, attacker, defender, atkSlot);
        double raw = rawLoss(atkSlot.men(), a.atk() * am.atkMul(), d.def() * defMul, 1.0);
        int[] loss = applyLosses(defSlot.men(), raw);
        defSlot.setMen(defSlot.men() - loss[0]);
        defSlot.setWounded(defSlot.wounded() + loss[1]);
        return new Strike(atkSlot.slot(), atkSlot.troop(), defSlot.slot(), defSlot.troop(), loss[0], loss[1], 0,
            a.atk(), d.def());
    }

    // ------------------------------------------------------------------ 城防

    /** 按兵种池生成虚拟守城阵列：前锋取近战兵最多者，两翼取次之，后军弓兵。 */
    public static List<GarrisonSlot> garrison(City city) {
        List<TroopType> melee = new ArrayList<>(List.of(TroopType.INFANTRY, TroopType.SPEAR, TroopType.CAVALRY));
        melee.sort(Comparator.comparingInt((TroopType t) -> city.pool().ready(t)).reversed());
        List<GarrisonSlot> slots = new ArrayList<>();
        slots.add(new GarrisonSlot(SlotId.VANGUARD, melee.get(0), city.pool().ready(melee.get(0))));
        slots.add(new GarrisonSlot(SlotId.LEFT, melee.get(1), city.pool().ready(melee.get(1))));
        slots.add(new GarrisonSlot(SlotId.RIGHT, melee.get(2), city.pool().ready(melee.get(2))));
        slots.add(new GarrisonSlot(SlotId.REAR, TroopType.ARCHER, city.pool().ready(TroopType.ARCHER)));
        return slots;
    }

    /** 守军可战人数（不含攻城兵）。 */
    public static int garrisonMen(City city) {
        int n = 0;
        for (GarrisonSlot s : garrison(city)) {
            n += s.men();
        }
        return n;
    }

    private static GarrisonSlot garrisonFront(City city) {
        List<GarrisonSlot> slots = garrison(city);
        for (GarrisonSlot s : slots) {
            if (s.men() > 0) {
                return s;
            }
        }
        return slots.get(0);
    }

    /** 攻城军对城的一次出手：削减守军、损伤城墙。 */
    public static Strike siegeStrike(Campaign campaign, Army attacker, City city) {
        FormationSlot atkSlot = contactSlot(attacker);
        if (atkSlot == null) {
            return Strike.NONE;
        }
        double wallRatio = city.wall() / (double) Math.max(city.wallMax(), 1);
        double cover = 1 - 0.40 * wallRatio;
        GarrisonSlot defSlot = garrisonFront(city);
        Fighter af = fighterOf(campaign, attacker);
        boolean rain = campaign.raining();
        AtkDef a = slotAtkDef(af, atkSlot.troop(), campaign.map().terrainAt(attacker.hex()), rain, true, true,
            defSlot.troop(), Double.NaN);
        AtkDef d = slotAtkDef(fighterOf(campaign, city), defSlot.troop(), Terrain.CITY, rain, false, true,
            atkSlot.troop(), wallRatio);
        BattleSkills.Mods am = BattleSkills.attackMods(campaign, attacker, atkSlot, Terrain.CITY, true);
        double raw = rawLoss(atkSlot.men(), a.atk() * am.atkMul(), d.def(), cover);
        int fighting = garrisonMen(city);
        int[] loss = applyLosses(fighting, raw);
        deductFromPool(city, defSlot.troop(), loss[0], loss[1]);

        double s = CombatStats.publicState(attacker.morale(), attacker.fatigue(), 0);
        int wall = (int) Math.floor(wallDamage(attacker, atkSlot, af.five().lead(), s) * am.wallMul());
        city.setWall(Math.max(0, city.wall() - wall));
        if (fighting > 0) {
            city.setMorale(Math.max(0, city.morale() - (int) Math.ceil(60.0 * loss[0] / Math.max(1, fighting))));
        }
        return new Strike(atkSlot.slot(), atkSlot.troop(), defSlot.slot(), defSlot.troop(), loss[0], loss[1], wall,
            a.atk(), d.def());
    }

    /** 守军反击攻城军（城墙掩护只保护守军，不影响反击）。守军士气低于 20 时不再出手。 */
    public static Strike garrisonCounter(Campaign campaign, City city, Army besieger) {
        FormationSlot target = contactSlot(besieger);
        GarrisonSlot from = garrisonFront(city);
        if (target == null || from.men() <= 0 || city.morale() < 20) {
            return Strike.NONE;
        }
        boolean rain = campaign.raining();
        AtkDef a = slotAtkDef(fighterOf(campaign, city), from.troop(), Terrain.CITY, rain, true, true,
            target.troop(), Double.NaN);
        AtkDef d = slotAtkDef(fighterOf(campaign, besieger), target.troop(),
            campaign.map().terrainAt(besieger.hex()), rain, false, true, from.troop(), Double.NaN);
        double defMul = BattleSkills.defenseMul(campaign, besieger, target);
        double raw = rawLoss(from.men(), a.atk(), d.def() * defMul, 1.0);
        int[] loss = applyLosses(target.men(), raw);
        target.setMen(target.men() - loss[0]);
        target.setWounded(target.wounded() + loss[1]);
        return new Strike(from.slot(), from.troop(), target.slot(), target.troop(), loss[0], loss[1], 0,
            a.atk(), d.def());
    }

    /** 攻墙损伤：有器械且有攻城兵操作时按器械，否则按兵种系数。 */
    public static int wallDamage(Army army, FormationSlot slot, int lead, double s) {
        boolean crew = slot.troop() == TroopType.SIEGE && slot.men() > 0;
        double lf = 0.55 + 0.005 * lead;
        if (crew && army.engines().catapult() > 0) {
            return (int) Math.floor(80 * 2.5 * lf * s) * army.engines().catapult();
        }
        if (crew && army.engines().ram() > 0) {
            return (int) Math.floor(80 * 2.0 * lf * s) * army.engines().ram();
        }
        if (crew && army.engines().tower() > 0) {
            return (int) Math.floor(80 * 1.2 * lf * s) * army.engines().tower();
        }
        double coeff = switch (slot.troop()) {
            case CAVALRY -> 0.4;
            case ARCHER -> 0.5;
            case SPEAR -> 0.8;
            default -> 1.0;
        };
        return (int) Math.floor((slot.men() / 50.0) * coeff * lf * s);
    }

    private static void deductFromPool(City city, TroopType preferred, int applied, int wounded) {
        List<TroopType> order = new ArrayList<>(List.of(preferred));
        for (TroopType t : new TroopType[] {TroopType.INFANTRY, TroopType.SPEAR, TroopType.CAVALRY,
            TroopType.ARCHER, TroopType.SIEGE}) {
            if (t != preferred) {
                order.add(t);
            }
        }
        int remain = applied;
        int woundLeft = wounded;
        for (TroopType t : order) {
            if (remain <= 0) {
                break;
            }
            int take = Math.min(city.pool().ready(t), remain);
            city.pool().setReady(t, city.pool().ready(t) - take);
            remain -= take;
            int hurt = Math.min(take, woundLeft);
            city.pool().setWounded(t, city.pool().wounded(t) + hurt);
            woundLeft -= hurt;
        }
    }
}