package com.jianghan.fengyun.sim.battle;

import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.CombatStats;
import com.jianghan.fengyun.sim.army.FormationSlot;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.OfficerRole;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.Dice;
import com.jianghan.fengyun.sim.world.HexMath;
import java.util.Optional;

/** 十倍兵力劝降城池与势力（设计书 16.7）。 */
public final class Surrender {

    private Surrender() {
    }

    public static int adjacentMen(Campaign campaign, String factionId, City city) {
        int n = 0;
        for (Army a : campaign.armies()) {
            if (a.factionId().equals(factionId) && HexMath.distance(a.hex(), city.hex()) <= 1) {
                n += a.men();
            }
        }
        return n;
    }

    public static int totalMen(Campaign campaign, String factionId) {
        int n = 0;
        for (City c : campaign.citiesOf(factionId)) {
            n += c.pool().totalReady();
        }
        for (Army a : campaign.armies()) {
            if (a.factionId().equals(factionId)) {
                n += a.men();
            }
        }
        return n;
    }

    public static Optional<String> cityBlocker(Campaign campaign, Army army, City city) {
        if (city.factionId().equals(army.factionId())) {
            return Optional.of("该城已是己方");
        }
        if (!campaign.hostile(army.factionId(), city.factionId())) {
            return Optional.of("同盟或停战期间不能劝降");
        }
        if (HexMath.distance(army.hex(), city.hex()) > 1) {
            return Optional.of("须有军队与该城相邻");
        }
        int garrison = Combat.garrisonMen(city);
        if (garrison <= 0) {
            return Optional.of("守军已空，直接攻城即可");
        }
        int men = adjacentMen(campaign, army.factionId(), city);
        int need = campaign.crushed(city.factionId()) ? 2 : 10;
        if (men < garrison * need) {
            return Optional.of(need == 2 ? "相邻兵力须达到守军的两倍" : "相邻兵力须达到守军的十倍");
        }
        if (campaign.citySurrenderTried(city.id())) {
            return Optional.of("本旬已劝降过该城");
        }
        return Optional.empty();
    }

    public static double cityRate(Campaign campaign, Army army, City city) {
        int garrison = Math.max(1, Combat.garrisonMen(city));
        double ratio = adjacentMen(campaign, army.factionId(), city) / (double) garrison;
        int deficit = Math.max(0, 70 - city.loyalty());
        if (campaign.crushed(city.factionId())) {
            return CombatStats.clamp(0.72, 0.96, 0.78 + 0.01 * deficit);
        }
        return CombatStats.clamp(0.45, 0.92, 0.55 + 0.01 * deficit + 0.02 * (ratio - 10));
    }

    public static String city(Campaign campaign, Army army, City city) {
        String err = cityBlocker(campaign, army, city).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        campaign.markCitySurrender(city.id());
        double rate = cityRate(campaign, army, city);
        boolean ok = Dice.roll(campaign, "surrenderCity|" + city.id()) < rate;
        if (!ok) {
            city.setMorale(Math.max(0, city.morale() - 4));
            String text = armyName(campaign, army) + "劝降" + city.name() + "失败，守军士气下降。";
            campaign.log(text);
            return text;
        }
        int half = Combat.garrisonMen(city) / 2;
        occupyCity(campaign, army, city, half);
        String text = city.name() + "开城投降，" + campaign.faction(army.factionId()).name() + "接管。";
        campaign.log(text);
        return text;
    }

    public static Optional<String> factionBlocker(Campaign campaign, String from, String to) {
        if (campaign.citiesOf(to).isEmpty()) {
            return Optional.of("对方已无城池");
        }
        if (campaign.diplomacyUsed(from)) {
            return Optional.of("本旬已经外交过");
        }
        int mine = totalMen(campaign, from);
        int theirs = Math.max(1, totalMen(campaign, to));
        int need = campaign.crushed(to) ? 2 : 10;
        if (mine < theirs * need) {
            return Optional.of(need == 2 ? "总兵力须达到对方的两倍" : "总兵力须达到对方的十倍");
        }
        return Optional.empty();
    }

    public static double factionRate(Campaign campaign, String from, String to) {
        double ratio = totalMen(campaign, from) / (double) Math.max(1, totalMen(campaign, to));
        int cities = campaign.citiesOf(from).size() - campaign.citiesOf(to).size();
        if (campaign.crushed(to)) {
            return CombatStats.clamp(0.70, 0.95, 0.75 + 0.03 * cities);
        }
        return CombatStats.clamp(0.35, 0.85, 0.40 + 0.03 * (ratio - 10) + 0.05 * cities);
    }

    /** 电脑请降：战胜方按当前劝降成功率决定是否接受。 */
    public static boolean acceptOffer(Campaign campaign, String winner, String loser) {
        if (campaign.citiesOf(loser).isEmpty()) {
            return false;
        }
        double rate = factionRate(campaign, winner, loser);
        boolean ok = Dice.roll(campaign, "offer|" + loser + "|" + winner) < rate;
        if (ok) {
            applyFactionSurrender(campaign, winner, loser);
        }
        return ok;
    }

    /** 玩家接受电脑劝降。 */
    public static String acceptPending(Campaign campaign) {
        String from = campaign.pendingSurrenderFrom();
        String to = campaign.pendingSurrenderTo();
        if (from == null || to == null) {
            throw new IllegalStateException("当前没有待决的劝降");
        }
        applyFactionSurrender(campaign, from, to);
        campaign.clearPendingSurrender();
        String text = campaign.faction(to).name() + "向" + campaign.faction(from).name() + "投降。";
        campaign.log(text);
        return text;
    }

    public static String faction(Campaign campaign, String from, String to) {
        String err = factionBlocker(campaign, from, to).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        campaign.markDiplomacy(from);
        double rate = factionRate(campaign, from, to);
        boolean ok = Dice.roll(campaign, "surrenderFaction|" + to) < rate;
        if (!ok) {
            campaign.addRelation(from, to, -10);
            String text = campaign.faction(from).name() + "劝降" + campaign.faction(to).name() + "失败。";
            campaign.log(text);
            return text;
        }
        applyFactionSurrender(campaign, from, to);
        String text = campaign.faction(to).name() + "向" + campaign.faction(from).name() + "投降。";
        campaign.log(text);
        return text;
    }

    static void applyFactionSurrender(Campaign campaign, String from, String to) {
        for (City city : campaign.citiesOf(to)) {
            for (Officer o : campaign.officers()) {
                if (city.id().equals(o.cityId()) && to.equals(o.factionId())) {
                    o.setFactionId(from);
                    o.placeInCity(city.id(), o.role() == OfficerRole.GOVERNOR ? OfficerRole.GOVERNOR : OfficerRole.IDLE);
                }
            }
            city.setFactionId(from);
            campaign.capturedThisDecade().add(city.id());
        }
        for (Army a : campaign.armies()) {
            if (a.factionId().equals(to)) {
                City dest = campaign.citiesOf(from).stream().findFirst().orElse(null);
                if (dest != null) {
                    for (Officer o : campaign.officers()) {
                        if (a.id().equals(o.armyId())) {
                            o.setFactionId(from);
                        }
                    }
                    com.jianghan.fengyun.sim.army.Armies.enterCity(campaign, a, dest);
                }
            }
        }
        for (Officer o : campaign.officers()) {
            if (to.equals(o.factionId()) && !o.isCaptured()) {
                City home = campaign.citiesOf(from).isEmpty() ? null : campaign.citiesOf(from).get(0);
                if (home != null) {
                    o.setFactionId(from);
                    if (o.cityId() == null) {
                        o.placeInCity(home.id(), OfficerRole.IDLE);
                    }
                }
            }
        }
        campaign.clearCrush(to);
        campaign.invalidateTerritory();
    }

    /** 劝降成功后的易主：武将全部被俘，一半守军编入劝降军（不超过该军当前阵位空额，余下入城）。 */
    static void occupyCity(Campaign campaign, Army army, City city, int halfJoin) {
        String old = city.factionId();
        String winner = army.factionId();
        for (Officer o : campaign.officers()) {
            if (city.id().equals(o.cityId())) {
                o.capture(winner, city.id());
            }
        }
        city.setGovernorId(null);
        int join = Math.min(halfJoin, Math.max(0, CombatStats.leadCap(campaign.officer(army.generalId()).stats().lead()) - army.men()));
        int taken = 0;
        for (TroopType t : TroopType.values()) {
            int ready = city.pool().ready(t);
            int take = Math.min(ready, join - taken);
            if (take > 0) {
                FormationSlot slot = firstSlot(army, t);
                slot.setMen(slot.men() + take);
                taken += take;
            }
            city.pool().setReady(t, 0);
            city.pool().setWounded(t, 0);
        }
        city.setFactionId(winner);
        campaign.invalidateTerritory();
        city.setLoyalty(Math.max(0, city.loyalty() - 15));
        city.setGold((int) Math.floor(city.gold() * 0.8));
        city.setFood((int) Math.floor(city.food() * 0.8));
        campaign.capturedThisDecade().add(city.id());
        army.setHex(city.hex());
        com.jianghan.fengyun.sim.army.Armies.enterCity(campaign, army, city);
    }

    private static FormationSlot firstSlot(Army army, TroopType t) {
        for (FormationSlot s : army.slots()) {
            if (s.troop() == t) {
                return s;
            }
        }
        return army.slots().get(0);
    }

    private static String armyName(Campaign campaign, Army army) {
        return campaign.bannerText(army) + "字旗";
    }
}
