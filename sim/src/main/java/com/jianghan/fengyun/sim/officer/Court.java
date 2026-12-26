package com.jianghan.fengyun.sim.officer;

import com.jianghan.fengyun.sim.army.CombatStats;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.Dice;
import java.util.Comparator;
import java.util.Optional;

/** 内政中的褒奖、酒馆招揽与招降俘虏（设计书 16.1、16.5）。 */
public final class Court {

    public static final int REWARD_GOLD = 100;
    public static final int TAVERN_GOLD = 100;
    public static final int RECRUIT_GOLD = 80;

    private Court() {
    }

    public static Optional<String> rewardBlocker(Campaign campaign, City city, String officerId) {
        Officer o = campaign.officer(officerId);
        if (!city.factionId().equals(o.factionId()) || o.cityId() == null || !o.cityId().equals(city.id())) {
            return Optional.of("只能褒奖本城未出征的武将");
        }
        if (o.isCaptured()) {
            return Optional.of("俘虏不能褒奖");
        }
        if (Loyalty.skipReward(campaign, o)) {
            return Optional.of(campaign.isRuler(o) ? "君主不必褒奖" : "义兄弟不必褒奖");
        }
        if (o.loyalty() >= 100) {
            return Optional.of("忠诚已满");
        }
        if (o.rewardedDecade() == campaign.decade()) {
            return Optional.of("本旬已经褒奖过");
        }
        if (city.gold() < REWARD_GOLD) {
            return Optional.of("金不足 " + REWARD_GOLD);
        }
        return Optional.empty();
    }

    public static int rewardGain(Campaign campaign, City city) {
        Officer exec = bestCharisma(campaign, city);
        int cha = exec == null ? 40 : exec.stats().cha();
        return Math.max(1, cha / 10);
    }

    public static String reward(Campaign campaign, City city, String officerId) {
        String err = rewardBlocker(campaign, city, officerId).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        Officer o = campaign.officer(officerId);
        city.setGold(city.gold() - REWARD_GOLD);
        Loyalty.set(campaign, o, o.loyalty() + rewardGain(campaign, city));
        o.setRewardedDecade(campaign.decade());
        String text = city.name() + "褒奖" + o.name() + "，忠诚升至 " + o.loyalty() + "。";
        campaign.log(text);
        return text;
    }

    public static Optional<String> tavernBlocker(Campaign campaign, City city) {
        if (campaign.tavernTried(city.id())) {
            return Optional.of("本旬已经招揽过");
        }
        if (campaign.tavernVisitor(city.id()).isEmpty()) {
            return Optional.of("酒馆里暂时没有在野武将");
        }
        if (bestCharisma(campaign, city) == null) {
            return Optional.of("城中没有可执行的武将");
        }
        if (city.gold() < TAVERN_GOLD) {
            return Optional.of("金不足 " + TAVERN_GOLD);
        }
        return Optional.empty();
    }

    public static double tavernRate(Campaign campaign, City city, Person target) {
        Officer exec = bestCharisma(campaign, city);
        int cha = exec == null ? 40 : exec.stats().cha();
        return CombatStats.clamp(0.08, 0.90, 0.32 + 0.006 * (cha - target.ambition()) + 0.002 * (city.loyalty() - 50));
    }

    public static String tavernRecruit(Campaign campaign, City city) {
        String err = tavernBlocker(campaign, city).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        Person target = campaign.tavernVisitor(city.id()).orElseThrow();
        city.setGold(city.gold() - TAVERN_GOLD);
        campaign.markTavernTried(city.id());
        double rate = tavernRate(campaign, city, target);
        boolean ok = Dice.roll(campaign, "tavern|" + city.id() + "|" + target.id()) < rate;
        campaign.clearTavern(city.id());
        if (ok) {
            Officer o = new Officer("o_" + target.id(), target, city.factionId(), city.id(), OfficerRole.IDLE);
            campaign.addOfficer(o);
            String text = city.name() + "招揽到" + target.name() + "。";
            campaign.log(text);
            return text;
        }
        String text = city.name() + "招揽" + target.name() + "失败，此人离开。";
        campaign.log(text);
        return text;
    }

    public static Optional<String> recruitBlocker(Campaign campaign, City city, String captiveId) {
        Officer captive = campaign.officer(captiveId);
        if (!captive.isCaptured() || !city.factionId().equals(captive.capturedBy())
            || !city.id().equals(captive.prisonCityId())) {
            return Optional.of("该将不是关在本城的俘虏");
        }
        if (captive.recruitedDecade() == campaign.decade()) {
            return Optional.of("本旬已经招降过该将");
        }
        if (bestCharisma(campaign, city) == null) {
            return Optional.of("城中没有可执行的武将");
        }
        if (city.gold() < RECRUIT_GOLD) {
            return Optional.of("金不足 " + RECRUIT_GOLD);
        }
        return Optional.empty();
    }

    public static double recruitRate(Campaign campaign, City city, Officer captive) {
        Officer exec = bestCharisma(campaign, city);
        int cha = exec == null ? 40 : exec.stats().cha();
        double extra = captive.loyalty() < 40 ? 0.15 : 0;
        return CombatStats.clamp(0.08, 0.85, 0.22 + 0.005 * (cha - captive.loyalty()) + extra);
    }

    public static String recruit(Campaign campaign, City city, String captiveId) {
        String err = recruitBlocker(campaign, city, captiveId).orElse(null);
        if (err != null) {
            throw new IllegalStateException(err);
        }
        Officer captive = campaign.officer(captiveId);
        city.setGold(city.gold() - RECRUIT_GOLD);
        captive.setRecruitedDecade(campaign.decade());
        double rate = recruitRate(campaign, city, captive);
        boolean ok = Dice.roll(campaign, "recruit|" + captive.id()) < rate;
        if (ok) {
            captive.setFactionId(city.factionId());
            Loyalty.set(campaign, captive, 60);
            captive.placeInCity(city.id(), OfficerRole.IDLE);
            String text = city.name() + "招降" + captive.name() + "成功。";
            campaign.log(text);
            return text;
        }
        Loyalty.set(campaign, captive, captive.loyalty() - 5);
        String text = city.name() + "招降" + captive.name() + "失败。";
        campaign.log(text);
        return text;
    }

    public static Officer bestCharisma(Campaign campaign, City city) {
        return campaign.officersIn(city.id()).stream()
            .filter(o -> !o.isCaptured() && o.factionId().equals(city.factionId()))
            .max(Comparator.comparingInt(o -> o.stats().cha()))
            .orElse(null);
    }

    public static Officer bestIntel(Campaign campaign, City city) {
        return campaign.officersIn(city.id()).stream()
            .filter(o -> !o.isCaptured() && o.factionId().equals(city.factionId()))
            .max(Comparator.comparingInt(o -> o.stats().intel()))
            .orElse(null);
    }
}
