package com.jianghan.fengyun.sim.army;

import com.jianghan.fengyun.sim.officer.Aptitude;
import com.jianghan.fengyun.sim.officer.Person;
import com.jianghan.fengyun.sim.officer.Specialty;
import com.jianghan.fengyun.sim.officer.Stats5;
import com.jianghan.fengyun.sim.world.Terrain;
import java.util.List;

/**
 * 兵种、地形与五维折算的数值表和公式，数值逐项来自原型 stats.ts（设计书第 6 节）。
 */
public final class CombatStats {

    private CombatStats() {
    }

    public static double troopAtk(TroopType t) {
        return switch (t) {
            case CAVALRY -> 1.10;
            case INFANTRY -> 1.00;
            case SPEAR -> 1.05;
            case ARCHER -> 1.00;
            case SIEGE -> 0.65;
        };
    }

    public static double troopDef(TroopType t) {
        return switch (t) {
            case CAVALRY -> 0.95;
            case INFANTRY -> 1.10;
            case SPEAR -> 1.00;
            case ARCHER -> 0.80;
            case SIEGE -> 0.70;
        };
    }

    /** 骑克步、步克枪、枪克骑；弓兵不入克制环，近战最弱。 */
    public static double counter(TroopType attacker, TroopType defender, boolean melee) {
        if (attacker == TroopType.ARCHER) {
            return melee ? 0.5 : 1.0;
        }
        if (attacker == TroopType.SIEGE || defender == TroopType.SIEGE) {
            return 1.0;
        }
        return switch (attacker) {
            case CAVALRY -> defender == TroopType.INFANTRY ? 1.25 : defender == TroopType.SPEAR ? 0.85 : 1.0;
            case INFANTRY -> defender == TroopType.SPEAR ? 1.25 : defender == TroopType.CAVALRY ? 0.85 : 1.0;
            case SPEAR -> defender == TroopType.CAVALRY ? 1.25 : defender == TroopType.INFANTRY ? 0.85 : 1.0;
            default -> 1.0;
        };
    }

    /** 兵种在某地形上的攻击修正（设计书 5「兵种地形攻击修正」）。 */
    public static double terrainTroopAtk(Terrain terrain, TroopType t) {
        return switch (terrain) {
            case PLAIN, GRASS -> t == TroopType.CAVALRY ? 0.15 : 0.0;
            case FOREST -> switch (t) {
                case CAVALRY -> -0.25;
                case INFANTRY -> 0.10;
                case SPEAR -> -0.05;
                case ARCHER -> -0.15;
                default -> 0.0;
            };
            case HILL -> switch (t) {
                case CAVALRY -> -0.15;
                case INFANTRY -> 0.05;
                case SPEAR -> 0.05;
                case ARCHER -> 0.15;
                default -> 0.0;
            };
            case PASS -> switch (t) {
                case CAVALRY -> -0.20;
                case INFANTRY -> 0.10;
                case SPEAR -> 0.15;
                case ARCHER -> 0.10;
                default -> 0.0;
            };
            case WETLAND, RIVER -> switch (t) {
                case CAVALRY -> -0.35;
                case INFANTRY -> -0.10;
                case SPEAR -> -0.10;
                case ARCHER -> -0.05;
                default -> 0.0;
            };
            case SAND -> switch (t) {
                case CAVALRY -> -0.05;
                case INFANTRY, SPEAR -> -0.05;
                default -> 0.0;
            };
            default -> 0.0;
        };
    }

    /** 据守该格的防御修正。 */
    public static double terrainDef(Terrain terrain) {
        return switch (terrain) {
            case FOREST -> 0.15;
            case HILL -> 0.25;
            case PASS -> 0.30;
            case WETLAND, RIVER -> -0.10;
            case GATE -> 0.30;
            case FORT -> 0.20;
            default -> 0.0;
        };
    }

    public static int leadCap(int lead) {
        return 4000 + 120 * lead;
    }

    public static double baseAttack(double lead, double war, double training) {
        return 50 + 0.5 * lead + 0.3 * war + 0.2 * training;
    }

    public static double baseDefense(double lead, double training, double intel) {
        return 50 + 0.5 * lead + 0.3 * training + 0.2 * intel;
    }

    /** 公共状态 s：士气、疲劳、缺粮。 */
    public static double publicState(double morale, double fatigue, double hungerRate) {
        double v = 1 + 0.004 * (morale - 70) - 0.003 * fatigue - 0.3 * hungerRate;
        return Math.max(0.5, Math.min(1.15, v));
    }

    public static double clamp(double lo, double hi, double v) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** 战斗五人折算：副手能力超出主将的部分取 30%；无军师则智力策略 −10（此处不折算）。 */
    public static Stats5 effectiveStats(Person general, Person strategist, List<Person> lieutenants) {
        int lead = best(general, lieutenants, 0);
        int war = best(general, lieutenants, 1);
        int pol = best(general, lieutenants, 3);
        int cha = best(general, lieutenants, 4);
        Person strat = strategist != null ? strategist : general;
        double intelBase = strat.stats().intel();
        double boost = Math.max(0, general.stats().intel() - intelBase);
        for (Person l : lieutenants) {
            boost = Math.max(boost, l.stats().intel() - intelBase);
        }
        int intel = (int) Math.round(intelBase + 0.3 * boost);
        return new Stats5(clampStat(lead), clampStat(war), clampStat(intel), clampStat(pol), clampStat(cha));
    }

    private static int best(Person g, List<Person> lieutenants, int key) {
        double base = stat(g.stats(), key);
        double m = 0;
        for (Person l : lieutenants) {
            m = Math.max(m, stat(l.stats(), key) - base);
        }
        return (int) Math.round(base + 0.3 * m);
    }

    private static int stat(Stats5 s, int key) {
        return switch (key) {
            case 0 -> s.lead();
            case 1 -> s.war();
            case 2 -> s.intel();
            case 3 -> s.pol();
            default -> s.cha();
        };
    }

    private static int clampStat(int v) {
        return Math.max(1, Math.min(100, v));
    }

    public static double aptitudeBonus(Person general, TroopType t) {
        Aptitude a = general == null ? Aptitude.A : general.aptitude(t == TroopType.SIEGE ? TroopType.INFANTRY : t);
        return a.modifier();
    }

    public static double defendBonus(Person general) {
        return general != null && general.specialty() == Specialty.DEFENDER ? 0.05 : 0.0;
    }

    /** 日耗粮：（可战兵 + 0.5×伤兵）/100，野外再 ×1.2，均上取整。 */
    public static int dailyFoodNeed(int men, int wounded, boolean field) {
        int base = (int) Math.ceil((men + 0.5 * wounded) / 100.0);
        return field ? (int) Math.ceil(base * 1.2) : base;
    }
}