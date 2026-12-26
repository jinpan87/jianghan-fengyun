package com.jianghan.fengyun.sim.battle;

import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.CombatStats;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.FormationSlot;
import com.jianghan.fengyun.sim.army.Marching;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.Person;
import com.jianghan.fengyun.sim.officer.Stats5;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.world.Terrain;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 出手公式（设计书第 6、7、66 节）：
 * 减员 = 0.06 × 出手阵位可战兵 × 限(0.5, 1.6, 攻/防) × 掩护，单次最多打掉受击阵位 50%，其中 40% 转伤兵。
 * 相邻野战由各有兵阵位分别出手后合并；后军弓兵可对距离 2 的敌军远射。
 */
public final class Combat {

    /** 守军与攻方在公式里的「军」：能力、训练、士气、疲劳、阵型。 */
    public record Fighter(Stats5 five, Person general, int training, int morale, int fatigue, Formation formation) {
    }

    /** 虚拟守城阵列的一个阵位。 */
    public record GarrisonSlot(SlotId slot, TroopType troop, int men) {
    }

    private static final Stats5 FALLBACK = new Stats5(40, 40, 40, 40, 40);

    /** 日损基数（设计书 6.3、68.2）。v0.3.19 对照战后由 0.12 调到 0.06。 */
    public static final double LOSS_RATE = 0.06;

    /** 阵位打穿后传入下一层的系数（设计书 4A.1、66.4）。 */
    public static final double OVERFLOW = 0.70;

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
        double atk = a0 * troopAtk * s * CombatStats.clamp(0.5, 1.6, 1 + atkExtra);
        double def = d0 * troopDef * s * CombatStats.clamp(0.6, 1.8, 1 + defExtra);
        return new AtkDef(atk, def);
    }

    public static double rawLoss(int attackerMen, double atk, double def, double cover) {
        return LOSS_RATE * attackerMen * CombatStats.clamp(0.5, 1.6, atk / Math.max(def, 1)) * cover;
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
        return firstManned(army, SlotId.VANGUARD, SlotId.CENTER, SlotId.REAR, SlotId.LEFT, SlotId.RIGHT);
    }

    /** 按朝向选定接敌阵位；该阵位无兵时再按前锋、中军、后军、两翼回退。 */
    public static FormationSlot contactSlot(Army defender, Hex attackerHex) {
        SlotId prefer = facingSlot(defender, attackerHex);
        FormationSlot slot = defender.slot(prefer);
        if (slot.men() > 0) {
            return slot;
        }
        return contactSlot(defender);
    }

    public static int facing(Army army, Hex toward) {
        if (army.marchedFrom() != null && !army.marchedFrom().equals(army.hex())) {
            return HexMath.direction(army.marchedFrom(), army.hex());
        }
        if (army.mission() != null && army.mission().target() != null
            && !army.mission().target().equals(army.hex())) {
            return HexMath.direction(army.hex(), army.mission().target());
        }
        if (army.destination() != null && !army.destination().equals(army.hex())) {
            return HexMath.direction(army.hex(), army.destination());
        }
        if (toward != null && !toward.equals(army.hex())) {
            return HexMath.direction(army.hex(), toward);
        }
        return 0;
    }

    public static SlotId facingSlot(Army defender, Hex attackerHex) {
        int rel = HexMath.relative(facing(defender, attackerHex), HexMath.direction(defender.hex(), attackerHex));
        return switch (rel) {
            case 1, 2 -> SlotId.RIGHT;
            case 3 -> SlotId.REAR;
            case 4, 5 -> SlotId.LEFT;
            default -> SlotId.VANGUARD;
        };
    }

    public static boolean flankContact(Army defender, Hex attackerHex) {
        SlotId slot = facingSlot(defender, attackerHex);
        return slot == SlotId.LEFT || slot == SlotId.RIGHT;
    }

    public static boolean frontContact(Army defender, Hex attackerHex) {
        return facingSlot(defender, attackerHex) == SlotId.VANGUARD;
    }

    /** 野战出手：相邻时各有兵阵位分别打对方接敌阵位，合并后结算溢出。 */
    public static Strike fieldStrike(Campaign campaign, Army attacker, Army defender) {
        FormationSlot defSlot = contactSlot(defender, attacker.hex());
        if (defSlot == null) {
            return Strike.NONE;
        }
        boolean rain = campaign.raining();
        Terrain atkT = fieldTerrain(campaign, attacker);
        Terrain defT = fieldTerrain(campaign, defender);
        double raw = 0;
        FormationSlot first = null;
        double showAtk = 0;
        double showDef = 0;
        boolean flank = flankContact(defender, attacker.hex());
        boolean front = frontContact(defender, attacker.hex());
        for (FormationSlot atkSlot : attacker.slots()) {
            if (atkSlot.men() <= 0) {
                continue;
            }
            AtkDef a = adjustedAtk(fighterOf(campaign, attacker), atkSlot.troop(), atkT, rain, true, true,
                defSlot.troop(), Double.NaN, attacker.formation(), flank, false);
            AtkDef d = adjustedAtk(fighterOf(campaign, defender), defSlot.troop(), defT, rain, false, true,
                atkSlot.troop(), Double.NaN, defender.formation(), false, front);
            BattleSkills.Mods am = BattleSkills.attackMods(campaign, attacker, atkSlot, defT, false);
            double defMul = BattleSkills.defenseMul(campaign, defender, defSlot);
            BattleSkills.afterStrike(campaign, attacker, defender, atkSlot);
            raw += rawLoss(atkSlot.men(), a.atk() * am.atkMul(), d.def() * defMul, 1.0);
            if (first == null) {
                first = atkSlot;
                showAtk = a.atk();
                showDef = d.def();
            }
        }
        if (first == null) {
            return Strike.NONE;
        }
        int[] loss = applyAlong(defender, overflowChain(defSlot.slot()), raw);
        return new Strike(first.slot(), first.troop(), defSlot.slot(), defSlot.troop(), loss[0], loss[1], 0,
            showAtk, showDef);
    }

    /** 后军弓兵对距离 2 的敌军远射。本军与该敌相邻时不应调用。 */
    public static Strike fieldVolley(Campaign campaign, Army attacker, Army defender) {
        FormationSlot rear = attacker.slot(SlotId.REAR);
        FormationSlot defSlot = contactSlot(defender, attacker.hex());
        if (rear.men() <= 0 || rear.troop() != TroopType.ARCHER || defSlot == null) {
            return Strike.NONE;
        }
        boolean rain = campaign.raining();
        Terrain atkT = fieldTerrain(campaign, attacker);
        Terrain defT = fieldTerrain(campaign, defender);
        boolean flank = flankContact(defender, attacker.hex());
        boolean front = frontContact(defender, attacker.hex());
        AtkDef a = adjustedAtk(fighterOf(campaign, attacker), rear.troop(), atkT, rain, true, false,
            defSlot.troop(), Double.NaN, attacker.formation(), flank, false);
        AtkDef d = adjustedAtk(fighterOf(campaign, defender), defSlot.troop(), defT, rain, false, false,
            rear.troop(), Double.NaN, defender.formation(), false, front);
        BattleSkills.Mods am = BattleSkills.attackMods(campaign, attacker, rear, defT, false);
        double defMul = BattleSkills.defenseMul(campaign, defender, defSlot);
        BattleSkills.afterStrike(campaign, attacker, defender, rear);
        double raw = rawLoss(rear.men(), a.atk() * am.atkMul(), d.def() * defMul, 1.0);
        int[] loss = applyAlong(defender, overflowChain(defSlot.slot()), raw);
        return new Strike(rear.slot(), rear.troop(), defSlot.slot(), defSlot.troop(), loss[0], loss[1], 0,
            a.atk(), d.def());
    }

    public static boolean canVolley(Army army) {
        FormationSlot rear = army.slot(SlotId.REAR);
        return rear.men() > 0 && rear.troop() == TroopType.ARCHER;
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

    /** 攻城军对城的一次出手：各有兵阵位削减守军，墙损相加。 */
    public static Strike siegeStrike(Campaign campaign, Army attacker, City city) {
        GarrisonSlot defSlot = garrisonFront(city);
        Fighter af = fighterOf(campaign, attacker);
        boolean rain = campaign.raining();
        double wallRatio = city.wall() / (double) Math.max(city.wallMax(), 1);
        double cover = 1 - 0.40 * wallRatio;
        double raw = 0;
        int wall = 0;
        FormationSlot first = null;
        double showAtk = 0;
        double showDef = 0;
        double s = CombatStats.publicState(attacker.morale(), attacker.fatigue(), 0);
        for (FormationSlot atkSlot : attacker.slots()) {
            if (atkSlot.men() <= 0) {
                continue;
            }
            AtkDef a = slotAtkDef(af, atkSlot.troop(), campaign.map().terrainAt(attacker.hex()), rain, true, true,
                defSlot.troop(), Double.NaN);
            AtkDef d = slotAtkDef(fighterOf(campaign, city), defSlot.troop(), Terrain.CITY, rain, false, true,
                atkSlot.troop(), wallRatio);
            BattleSkills.Mods am = BattleSkills.attackMods(campaign, attacker, atkSlot, Terrain.CITY, true);
            raw += rawLoss(atkSlot.men(), a.atk() * am.atkMul(), d.def(), cover);
            wall += (int) Math.floor(wallDamage(attacker, atkSlot, af.five().lead(), s) * am.wallMul());
            if (first == null) {
                first = atkSlot;
                showAtk = a.atk();
                showDef = d.def();
            }
        }
        if (first == null) {
            return Strike.NONE;
        }
        int fighting = garrisonMen(city);
        int[] loss = applyLosses(fighting, raw);
        deductFromPool(city, defSlot.troop(), loss[0], loss[1]);
        city.setWall(Math.max(0, city.wall() - wall));
        if (fighting > 0) {
            city.setMorale(Math.max(0, city.morale() - (int) Math.ceil(60.0 * loss[0] / Math.max(1, fighting))));
        }
        return new Strike(first.slot(), first.troop(), defSlot.slot(), defSlot.troop(), loss[0], loss[1], wall,
            showAtk, showDef);
    }

    /** 守军反击攻城军。城墙完好时后军弓兵按城上射程出手。守军士气低于 20 时不再出手。 */
    public static Strike garrisonCounter(Campaign campaign, City city, Army besieger) {
        FormationSlot target = contactSlot(besieger, city.hex());
        if (target == null || city.morale() < 20) {
            return Strike.NONE;
        }
        boolean rain = campaign.raining();
        double raw = 0;
        GarrisonSlot first = null;
        double showAtk = 0;
        double showDef = 0;
        boolean wallUp = city.wall() > 0;
        for (GarrisonSlot from : garrison(city)) {
            if (from.men() <= 0) {
                continue;
            }
            boolean ranged = wallUp && from.slot() == SlotId.REAR && from.troop() == TroopType.ARCHER;
            AtkDef a = slotAtkDef(fighterOf(campaign, city), from.troop(), Terrain.CITY, rain, true, !ranged,
                target.troop(), Double.NaN);
            AtkDef d = slotAtkDef(fighterOf(campaign, besieger), target.troop(),
                campaign.map().terrainAt(besieger.hex()), rain, false, !ranged, from.troop(), Double.NaN);
            double defMul = BattleSkills.defenseMul(campaign, besieger, target);
            raw += rawLoss(from.men(), a.atk(), d.def() * defMul, 1.0);
            if (first == null) {
                first = from;
                showAtk = a.atk();
                showDef = d.def();
            }
        }
        if (first == null) {
            GarrisonSlot from = garrisonFront(city);
            if (from.men() <= 0) {
                return Strike.NONE;
            }
            AtkDef a = slotAtkDef(fighterOf(campaign, city), from.troop(), Terrain.CITY, rain, true, true,
                target.troop(), Double.NaN);
            AtkDef d = slotAtkDef(fighterOf(campaign, besieger), target.troop(),
                campaign.map().terrainAt(besieger.hex()), rain, false, true, from.troop(), Double.NaN);
            double defMul = BattleSkills.defenseMul(campaign, besieger, target);
            raw = rawLoss(from.men(), a.atk(), d.def() * defMul, 1.0);
            first = from;
            showAtk = a.atk();
            showDef = d.def();
        }
        int[] loss = applyAlong(besieger, overflowChain(target.slot()), raw);
        return new Strike(first.slot(), first.troop(), target.slot(), target.troop(), loss[0], loss[1], 0,
            showAtk, showDef);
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

    private static FormationSlot firstManned(Army army, SlotId... order) {
        for (SlotId id : order) {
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

    private static Terrain fieldTerrain(Campaign campaign, Army army) {
        if (army.embarked() || Marching.openWater(campaign.map(), army.hex())) {
            return Terrain.PLAIN;
        }
        return campaign.map().terrainAt(army.hex());
    }

    private static AtkDef adjustedAtk(
        Fighter f, TroopType troop, Terrain terrain, boolean raining, boolean asAttacker, boolean melee,
        TroopType vsTroop, double wallRatio, Formation formation, boolean flank, boolean frontHit
    ) {
        AtkDef base = slotAtkDef(f, troop, terrain, raining, asAttacker, melee, vsTroop, wallRatio);
        double atk = base.atk();
        double def = base.def();
        if (asAttacker && formation == Formation.CRANE && flank) {
            atk *= 1.10;
        }
        if (!asAttacker && formation == Formation.CRANE && frontHit) {
            def *= 0.92;
        }
        return new AtkDef(atk, def);
    }

    static SlotId[] overflowChain(SlotId hit) {
        return switch (hit) {
            case VANGUARD -> new SlotId[] {SlotId.VANGUARD, SlotId.CENTER, SlotId.REAR};
            case LEFT -> new SlotId[] {SlotId.LEFT, SlotId.CENTER, SlotId.REAR};
            case RIGHT -> new SlotId[] {SlotId.RIGHT, SlotId.CENTER, SlotId.REAR};
            case REAR -> new SlotId[] {SlotId.REAR, SlotId.CENTER, SlotId.VANGUARD};
            case CENTER -> new SlotId[] {SlotId.CENTER, SlotId.REAR, SlotId.VANGUARD};
        };
    }

    /** 沿溢出链结算，返回合计减员与伤兵。 */
    static int[] applyAlong(Army army, SlotId[] chain, double raw) {
        int applied = 0;
        int wounded = 0;
        double left = raw;
        for (SlotId id : chain) {
            if (left <= 0) {
                break;
            }
            FormationSlot slot = army.slot(id);
            if (slot.men() <= 0) {
                continue;
            }
            int before = slot.men();
            int[] loss = applyLosses(before, left);
            slot.setMen(before - loss[0]);
            slot.setWounded(slot.wounded() + loss[1]);
            applied += loss[0];
            wounded += loss[1];
            if (slot.men() > 0) {
                break;
            }
            left = Math.max(0, left - loss[0]) * OVERFLOW;
        }
        return new int[] {applied, wounded};
    }
}