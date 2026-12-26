package com.jianghan.fengyun.sim.diplomacy;

import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.CombatStats;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Court;
import com.jianghan.fengyun.sim.officer.Loyalty;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.Dice;
import java.util.List;
import java.util.Optional;

/** 战略阶段的外交与计略（设计书 16.6）。 */
public final class Diplomacy {

    public static final int GOODWILL_GOLD = 200;
    public static final int SOW_GOLD = 100;
    public static final int FALSE_GOLD = 80;

    private Diplomacy() {
    }

    public static Optional<String> diplomacyBlocker(Campaign campaign, String from, String to) {
        if (from.equals(to)) {
            return Optional.of("不能对自己外交");
        }
        if (campaign.citiesOf(to).isEmpty()) {
            return Optional.of("对方已无城池");
        }
        if (campaign.diplomacyUsed(from)) {
            return Optional.of("本旬已经外交过");
        }
        return Optional.empty();
    }

    public static String goodwill(Campaign campaign, City city, String to) {
        String from = city.factionId();
        String err = diplomacyBlocker(campaign, from, to).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        if (city.gold() < GOODWILL_GOLD) {
            throw new IllegalStateException("金不足 " + GOODWILL_GOLD);
        }
        city.setGold(city.gold() - GOODWILL_GOLD);
        campaign.markDiplomacy(from);
        campaign.addRelation(from, to, 12);
        String text = campaign.faction(from).name() + "向" + campaign.faction(to).name()
            + "亲善，关系升至 " + campaign.relation(from, to) + "。";
        campaign.log(text);
        return text;
    }

    public static Optional<String> allyBlocker(Campaign campaign, String from, String to) {
        Optional<String> base = diplomacyBlocker(campaign, from, to);
        if (base.isPresent()) {
            return base;
        }
        if (campaign.relation(from, to) < 60) {
            return Optional.of("关系需达到 60");
        }
        if (campaign.hostile(from, to) && recentlyFought(campaign, from, to)) {
            return Optional.of("仍在交战，不能结盟");
        }
        return Optional.empty();
    }

    public static String ally(Campaign campaign, City city, String to) {
        String from = city.factionId();
        String err = allyBlocker(campaign, from, to).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        campaign.markDiplomacy(from);
        campaign.setAlliance(from, to, campaign.decade() + 9);
        String text = campaign.faction(from).name() + "与" + campaign.faction(to).name() + "结为同盟，为期九旬。";
        campaign.log(text);
        return text;
    }

    public static Optional<String> truceBlocker(Campaign campaign, String from, String to) {
        Optional<String> base = diplomacyBlocker(campaign, from, to);
        if (base.isPresent()) {
            return base;
        }
        if (campaign.relation(from, to) < 40) {
            return Optional.of("关系需达到 40");
        }
        return Optional.empty();
    }

    public static String truce(Campaign campaign, City city, String to) {
        String from = city.factionId();
        String err = truceBlocker(campaign, from, to).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        campaign.markDiplomacy(from);
        campaign.setTruce(from, to, campaign.decade() + 3);
        String text = campaign.faction(from).name() + "与" + campaign.faction(to).name() + "停战三旬。";
        campaign.log(text);
        return text;
    }

    public static Optional<String> plotBlocker(Campaign campaign, City city, String to) {
        if (city.factionId().equals(to)) {
            return Optional.of("不能对自己用计");
        }
        if (campaign.citiesOf(to).isEmpty()) {
            return Optional.of("对方已无城池");
        }
        if (!campaign.hostile(city.factionId(), to) && campaign.alliedOrTruce(city.factionId(), to)) {
            return Optional.of("同盟或停战期间不能用计");
        }
        if (campaign.plotUsed(city.factionId())) {
            return Optional.of("本旬已经用过计略");
        }
        if (Court.bestIntel(campaign, city) == null) {
            return Optional.of("城中没有可用的谋士");
        }
        return Optional.empty();
    }

    public static String sow(Campaign campaign, City city, String targetCityId) {
        City target = campaign.city(targetCityId);
        String err = plotBlocker(campaign, city, target.factionId()).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        if (city.gold() < SOW_GOLD) {
            throw new IllegalStateException("金不足 " + SOW_GOLD);
        }
        city.setGold(city.gold() - SOW_GOLD);
        campaign.markPlot(city.factionId());
        Officer exec = Court.bestIntel(campaign, city);
        int govIntel = campaign.governorOf(target).map(o -> o.stats().intel()).orElse(40);
        double rate = CombatStats.clamp(0.10, 0.75, 0.30 + 0.006 * (exec.stats().intel() - govIntel));
        boolean ok = Dice.roll(campaign, "sow|" + target.id()) < rate;
        if (!ok) {
            String text = exec.name() + "对" + target.name() + "离间失败。";
            campaign.log(text);
            return text;
        }
        Officer victim = campaign.officersIn(target.id()).stream()
            .filter(o -> !o.id().equals(target.governorId()))
            .findFirst().orElse(null);
        if (victim == null) {
            String text = exec.name() + "对" + target.name() + "离间，城中没有可离间的武将。";
            campaign.log(text);
            return text;
        }
        Loyalty.set(campaign, victim, victim.loyalty() - 15);
        String text = exec.name() + "离间" + target.name() + "，" + victim.name() + "忠诚降至 " + victim.loyalty() + "。";
        campaign.log(text);
        return text;
    }

    public static String falseReport(Campaign campaign, City city, String armyId) {
        Army army = campaign.army(armyId);
        String err = plotBlocker(campaign, city, army.factionId()).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        if (city.gold() < FALSE_GOLD) {
            throw new IllegalStateException("金不足 " + FALSE_GOLD);
        }
        city.setGold(city.gold() - FALSE_GOLD);
        campaign.markPlot(city.factionId());
        Officer exec = Court.bestIntel(campaign, city);
        int foeIntel = campaign.officer(army.generalId()).stats().intel();
        double rate = CombatStats.clamp(0.10, 0.75, 0.30 + 0.006 * (exec.stats().intel() - foeIntel));
        boolean ok = Dice.roll(campaign, "false|" + army.id()) < rate;
        if (ok) {
            army.setMorale(army.morale() - 8);
            String text = exec.name() + "对" + campaign.bannerText(army) + "字旗放出伪报，敌军士气下降。";
            campaign.log(text);
            return text;
        }
        String text = exec.name() + "对" + campaign.bannerText(army) + "字旗放出伪报，未能奏效。";
        campaign.log(text);
        return text;
    }

    private static boolean recentlyFought(Campaign campaign, String a, String b) {
        // 开局与同盟判定只看当前关系与是否仍互相攻击；首版不另记交战史。
        return false;
    }

    public static List<Army> visibleArmies(Campaign campaign, String factionId) {
        return campaign.armies().stream().filter(a -> a.factionId().equals(factionId)).toList();
    }
}
