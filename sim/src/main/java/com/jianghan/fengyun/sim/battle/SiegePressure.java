package com.jianghan.fengyun.sim.battle;

import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.ArmyStatus;
import com.jianghan.fengyun.sim.army.Mission;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.HexMath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 城下战事与领地入侵的每日结算（设计书第 18 节）。
 */
public final class SiegePressure {

    /** 城下有战事时，每日商业损失。 */
    public static final int DAILY_COMMERCE = 2;
    /** 城下有战事时，每日城墙损失。 */
    public static final int DAILY_WALL = 40;
    /** 领地被侵时，当日最少扣粮。 */
    public static final int INVASION_FOOD_MIN = 20;

    private SiegePressure() {
    }

    /** 城门相邻有敌对且仍可战的野战部队。 */
    public static boolean underAttack(Campaign campaign, City city) {
        return adjacentHostile(campaign, city, true) > 0;
    }

    /** 被围，或相邻有围而不攻的敌军。 */
    public static boolean besieged(Campaign campaign, City city) {
        if (DecadeSettlement.isBesieged(campaign, city)) {
            return true;
        }
        for (Army a : campaign.armies()) {
            if (!fighting(a) || !campaign.hostile(a.factionId(), city.factionId())) {
                continue;
            }
            if (HexMath.distance(a.hex(), city.hex()) != 1) {
                continue;
            }
            Mission m = a.mission();
            if (m != null && m.kind() == Mission.MissionKind.ATTACK_CITY
                && m.cityStance() == Mission.CityStance.BESIEGE) {
                return true;
            }
        }
        return false;
    }

    /** 遭攻击或包围，城墙与集市不能恢复。 */
    public static boolean underPressure(Campaign campaign, City city) {
        return underAttack(campaign, city) || besieged(campaign, city);
    }

    /** 该城所属领地上的敌军可战兵合计。 */
    public static int invadingMen(Campaign campaign, City city) {
        int n = 0;
        for (Army a : campaign.armies()) {
            if (!fighting(a) || !campaign.hostile(a.factionId(), city.factionId())) {
                continue;
            }
            if (campaign.territory().cityAt(a.hex()).map(city.id()::equals).orElse(false)) {
                n += a.men();
            }
        }
        return n;
    }

    public static boolean invaded(Campaign campaign, City city) {
        return invadingMen(campaign, city) > 0;
    }

    /** 占领胜方：相邻未溃败敌军中可战兵最多者，相同取军 id 较小者。 */
    public static Army capturer(Campaign campaign, City city) {
        List<Army> list = new ArrayList<>();
        for (Army a : campaign.armies()) {
            if (!fighting(a) || a.status() == ArmyStatus.RETREATING) {
                continue;
            }
            if (!campaign.hostile(a.factionId(), city.factionId())) {
                continue;
            }
            if (HexMath.distance(a.hex(), city.hex()) == 1) {
                list.add(a);
            }
        }
        return list.stream()
            .min(Comparator.comparingInt(Army::men).reversed().thenComparing(Army::id))
            .orElse(null);
    }

    public static boolean shouldFall(Campaign campaign, City city) {
        if (capturer(campaign, city) == null) {
            return false;
        }
        return city.wall() <= 0 || city.pool().totalReady() <= 0;
    }

    /** 日末先扣集市、城墙与入侵粮民心。占领由调用方随后执行。 */
    public static void applyDaily(Campaign campaign) {
        Map<String, Integer> invaders = new HashMap<>();
        for (City city : campaign.cities()) {
            if (underPressure(campaign, city)) {
                city.setCommerce(Math.max(0, city.commerce() - DAILY_COMMERCE));
                city.setWall(Math.max(0, city.wall() - DAILY_WALL));
            }
            int men = invadingMen(campaign, city);
            if (men > 0) {
                invaders.put(city.id(), men);
            }
        }
        for (Map.Entry<String, Integer> e : invaders.entrySet()) {
            City city = campaign.city(e.getKey());
            int food = Math.max(INVASION_FOOD_MIN, (int) Math.ceil(e.getValue() / 50.0));
            city.setFood(Math.max(0, city.food() - food));
            city.setLoyalty(Math.max(0, city.loyalty() - 1));
        }
    }

    /** 城池面板上的战况短句。 */
    public static String status(Campaign campaign, City city) {
        boolean attack = underAttack(campaign, city);
        boolean siege = besieged(campaign, city);
        boolean inv = invaded(campaign, city);
        if (!attack && !siege && !inv) {
            return "平稳";
        }
        StringBuilder s = new StringBuilder();
        if (attack) {
            s.append("遭攻击");
        }
        if (siege) {
            if (s.length() > 0) {
                s.append("、");
            }
            s.append("被围");
        }
        if (inv) {
            if (s.length() > 0) {
                s.append("、");
            }
            s.append("领地被侵");
        }
        if (attack || siege) {
            s.append("，城墙不能修复");
        }
        return s.toString();
    }

    private static int adjacentHostile(Campaign campaign, City city, boolean includeRetreating) {
        int n = 0;
        for (Army a : campaign.armies()) {
            if (!fighting(a) || (!includeRetreating && a.status() == ArmyStatus.RETREATING)) {
                continue;
            }
            if (campaign.hostile(a.factionId(), city.factionId())
                && HexMath.distance(a.hex(), city.hex()) == 1) {
                n++;
            }
        }
        return n;
    }

    private static boolean fighting(Army a) {
        return a.active() && a.men() > 0;
    }
}
