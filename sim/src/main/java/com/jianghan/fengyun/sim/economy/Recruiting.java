package com.jianghan.fengyun.sim.economy;

import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.Facility;
import com.jianghan.fengyun.sim.campaign.Campaign;

/** 常设征兵（设计书 4.3 增兵）：每旬末按公式增兵，驻军满即停，不透支。 */
public final class Recruiting {

    public static final int MIN_POPULATION_LEFT = 20_000;
    public static final int MIN_LOYALTY = 40;
    /** 每百人费用。 */
    public static final int GOLD_PER_100 = 15;
    public static final int FOOD_PER_100 = 20;
    /** 新兵训练与士气。 */
    public static final int NEW_TRAINING = 30;
    public static final int NEW_MORALE = 55;

    private Recruiting() {
    }

    /** 不增兵的原因；可以增兵则为 null。 */
    public static String blocker(City city) {
        if (city.pool().total() >= city.garrisonCap()) {
            return "驻军已满";
        }
        if (city.loyalty() < MIN_LOYALTY) {
            return "民心低于 " + MIN_LOYALTY;
        }
        if (city.population() <= MIN_POPULATION_LEFT) {
            return "居民不足";
        }
        return null;
    }

    /** 本旬末预计增兵数（不看常设开关，只看条件与公式）。 */
    public static int amount(Campaign campaign, City city) {
        if (blocker(city) != null) {
            return 0;
        }
        double b = Supervision.bonus(campaign, city, Facility.DRILL);
        int byPop = (int) Math.floor(city.population() * 0.004 * (0.5 + city.loyalty() / 200.0) * (1 + b) + 1e-9);
        int room = city.garrisonCap() - city.pool().total();
        int spare = city.population() - MIN_POPULATION_LEFT;
        int byGold = city.gold() / GOLD_PER_100 * 100;
        int byFood = city.food() / FOOD_PER_100 * 100;
        int n = Math.min(Math.min(byPop, room), Math.min(spare, Math.min(byGold, byFood)));
        return Math.max(0, n / 100 * 100);
    }

    /** 执行本旬增兵，返回实际增兵人数。 */
    public static int apply(Campaign campaign, City city) {
        int n = amount(campaign, city);
        if (n <= 0) {
            return 0;
        }
        city.setGold(city.gold() - n / 100 * GOLD_PER_100);
        city.setFood(city.food() - n / 100 * FOOD_PER_100);
        city.setPopulation(city.population() - n);
        city.setLoyalty(Math.max(0, city.loyalty() - Math.max(1, n / 500)));
        int old = city.pool().totalReady();
        city.setTraining((int) Math.floor((old * (double) city.training() + n * (double) NEW_TRAINING) / (old + n)));
        city.setMorale((int) Math.floor((old * (double) city.morale() + n * (double) NEW_MORALE) / (old + n)));
        int[] share = {40, 25, 20, 15};
        TroopType[] order = {TroopType.INFANTRY, TroopType.SPEAR, TroopType.ARCHER, TroopType.CAVALRY};
        int given = 0;
        for (int i = 0; i < order.length; i++) {
            int part = i == order.length - 1 ? n - given : n * share[i] / 100;
            given += part;
            city.pool().setReady(order[i], city.pool().ready(order[i]) + part);
        }
        return n;
    }
}