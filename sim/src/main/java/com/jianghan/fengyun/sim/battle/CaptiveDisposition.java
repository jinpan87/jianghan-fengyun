package com.jianghan.fengyun.sim.battle;

import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.CombatStats;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.Facility;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.Dice;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.faction.Personality;
import com.jianghan.fengyun.sim.officer.Court;
import com.jianghan.fengyun.sim.officer.Loyalty;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.OfficerRole;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 攻城略地后的俘获处置（设计书第 76 节）。
 * 君主较难抓住；活捉后招降容易让集团归附；斩杀后按继承人或地方接掌。
 */
public final class CaptiveDisposition {

    public enum Choice { HOLD, RELEASE, RECRUIT, EXECUTE }

    public enum Aftermath { SUCCESSION, LOCAL, ENDED }

    private CaptiveDisposition() {
    }

    /** 城破前先让君主有机会突围，再俘获仍留在城里的武将。 */
    public static void captureCityOfficers(Campaign campaign, City city, String winner) {
        evacuateRuler(campaign, city);
        for (Officer o : campaign.officers()) {
            if (city.id().equals(o.cityId())) {
                o.capture(winner, city.id());
            }
        }
    }

    /** 城破后把城中对方武将记入待处置名单。电脑俘获则直接关押。 */
    public static void afterCapture(Campaign campaign, City city, String oldFactionId, String captorFactionId) {
        List<Officer> taken = new ArrayList<>();
        for (Officer o : campaign.officers()) {
            if (o.isCaptured() && captorFactionId.equals(o.capturedBy()) && city.id().equals(o.prisonCityId())
                && oldFactionId.equals(o.factionId()) && !o.executed()) {
                taken.add(o);
            }
        }
        taken.sort(Comparator.comparing((Officer o) -> !o.id().equals(campaign.rulerId(oldFactionId)))
            .thenComparing(Officer::name));
        if (!campaign.playerOwns(captorFactionId)) {
            return;
        }
        for (Officer o : taken) {
            campaign.addPendingCaptive(new Campaign.PendingCaptive(o.id(), city.id(), captorFactionId, oldFactionId));
        }
        if (!taken.isEmpty()) {
            String names = taken.stream().map(Officer::name).reduce((a, b) -> a + "、" + b).orElse("");
            campaign.log(city.name() + "俘获" + names + "，等待处置。");
        }
    }

    public static String apply(Campaign campaign, String officerId, Choice choice) {
        Campaign.PendingCaptive pending = campaign.pendingCaptives().stream()
            .filter(p -> p.officerId().equals(officerId))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("该将不在待处置名单"));
        Officer officer = campaign.officer(officerId);
        City city = campaign.city(pending.cityId());
        boolean ruler = officerId.equals(campaign.rulerId(pending.oldFactionId()));
        if (choice == Choice.EXECUTE && !ruler) {
            throw new IllegalStateException("只有君主可以斩杀");
        }
        String text = switch (choice) {
            case HOLD -> hold(campaign, officer, city);
            case RELEASE -> release(campaign, officer, pending.oldFactionId());
            case RECRUIT -> recruit(campaign, officer, city, pending, ruler);
            case EXECUTE -> execute(campaign, officer, pending);
        };
        campaign.removePendingCaptive(officerId);
        campaign.log(text);
        return text;
    }

    /** 跳过演出时，尚未选择的俘虏一律关押。 */
    public static void holdAll(Campaign campaign) {
        for (Campaign.PendingCaptive pending : List.copyOf(campaign.pendingCaptives())) {
            apply(campaign, pending.officerId(), Choice.HOLD);
        }
    }

    public static double recruitRate(Campaign campaign, City city, Officer captive) {
        return Court.recruitRate(campaign, city, captive);
    }

    public static double rulerRecruitRate(Campaign campaign, City city, Officer ruler) {
        Officer exec = Court.bestCharisma(campaign, city);
        int cha = exec == null ? 40 : exec.stats().cha();
        double extra = ruler.loyalty() < 40 ? 0.08 : 0;
        return CombatStats.clamp(0.70, 0.95, 0.80 + 0.002 * (cha - ruler.loyalty()) + extra);
    }

    static void evacuateRuler(Campaign campaign, City city) {
        String factionId = city.factionId();
        String rulerId = campaign.rulerId(factionId);
        if (rulerId == null) {
            return;
        }
        Officer ruler = campaign.officer(rulerId);
        if (!city.id().equals(ruler.cityId()) || ruler.isCaptured() || ruler.executed() || ruler.wandering()) {
            return;
        }
        List<City> refuge = campaign.citiesOf(factionId).stream()
            .filter(c -> !c.id().equals(city.id()))
            .sorted(Comparator.comparing(City::id))
            .toList();
        double escapeRate = refuge.isEmpty() ? 0.20 : 0.75;
        if (Dice.roll(campaign, "rulerEscape|" + city.id() + "|" + ruler.id()) >= escapeRate) {
            return;
        }
        if (refuge.isEmpty()) {
            ruler.wander();
            campaign.log(ruler.name() + "从" + city.name() + "突围，离开战场。");
            return;
        }
        City dest = refuge.get(0);
        ruler.placeInCity(dest.id(), OfficerRole.IDLE);
        campaign.log(ruler.name() + "从" + city.name() + "突围，退往" + dest.name() + "。");
    }

    private static String hold(Campaign campaign, Officer officer, City city) {
        officer.capture(city.factionId(), city.id());
        return city.name() + "关押" + officer.name() + "。";
    }

    private static String release(Campaign campaign, Officer officer, String oldFactionId) {
        City home = homeCity(campaign, oldFactionId);
        if (home != null) {
            officer.setFactionId(oldFactionId);
            officer.placeInCity(home.id(), OfficerRole.IDLE);
            return officer.name() + "被释放，回到" + home.name() + "。";
        }
        officer.wander();
        return officer.name() + "被释放，离开战场。";
    }

    private static String recruit(
        Campaign campaign, Officer officer, City city, Campaign.PendingCaptive pending, boolean ruler
    ) {
        officer.setRecruitedDecade(campaign.decade());
        double rate = ruler ? rulerRecruitRate(campaign, city, officer) : recruitRate(campaign, city, officer);
        String key = (ruler ? "rulerRecruit|" : "captiveRecruit|") + officer.id();
        boolean ok = Dice.roll(campaign, key) < rate;
        if (!ok) {
            Loyalty.set(campaign, officer, officer.loyalty() - 5);
            officer.capture(pending.captorFactionId(), city.id());
            return city.name() + "招降" + officer.name() + "失败。";
        }
        officer.setFactionId(pending.captorFactionId());
        Loyalty.set(campaign, officer, 60);
        officer.placeInCity(city.id(), OfficerRole.IDLE);
        if (ruler) {
            Surrender.applyFactionSurrender(campaign, pending.captorFactionId(), pending.oldFactionId());
            return officer.name() + "投降，" + campaign.factionName(pending.oldFactionId())
                + "的城池尽归" + campaign.factionName(pending.captorFactionId()) + "。";
        }
        return city.name() + "招降" + officer.name() + "成功。";
    }

    private static String execute(Campaign campaign, Officer officer, Campaign.PendingCaptive pending) {
        officer.execute();
        Aftermath result = aftermath(campaign, pending.oldFactionId(), officer.id());
        return switch (result) {
            case SUCCESSION -> officer.name() + "被斩杀，"
                + campaign.officer(campaign.rulerId(pending.oldFactionId())).name() + "继位。";
            case LOCAL -> officer.name() + "被斩杀，没有指定继承人，剩余城池交给地方。";
            case ENDED -> officer.name() + "被斩杀，" + campaign.factionName(pending.oldFactionId()) + "势力终结。";
        };
    }

    static Aftermath aftermath(Campaign campaign, String factionId, String slainId) {
        List<City> remain = new ArrayList<>(campaign.citiesOf(factionId));
        if (remain.isEmpty()) {
            campaign.setHeir(factionId, null);
            return Aftermath.ENDED;
        }
        Officer heir = availableHeir(campaign, factionId, slainId);
        if (heir != null) {
            appoint(campaign, factionId, heir);
            return Aftermath.SUCCESSION;
        }
        localize(campaign, factionId);
        return Aftermath.LOCAL;
    }

    private static Officer availableHeir(Campaign campaign, String factionId, String slainId) {
        String heirId = campaign.heirId(factionId);
        if (heirId == null || heirId.equals(slainId)) {
            return null;
        }
        Officer heir = campaign.officer(heirId);
        if (!factionId.equals(heir.factionId()) || heir.executed() || heir.isCaptured() || heir.wandering()) {
            return null;
        }
        return heir;
    }

    private static void appoint(Campaign campaign, String factionId, Officer next) {
        campaign.setRuler(factionId, next.id());
        Faction old = campaign.faction(factionId);
        if (!campaign.isFounded(factionId) && !old.name().equals(next.name())) {
            campaign.replaceFaction(new Faction(old.id(), next.name(), old.colorRgb(), old.personality(), old.isPlayer()));
        }
        designateNextHeir(campaign, factionId, next);
        campaign.log(next.name() + "继任" + campaign.faction(factionId).name() + "君主。");
    }

    private static void designateNextHeir(Campaign campaign, String factionId, Officer ruler) {
        String heirPerson = Campaign.designatedHeirPerson(ruler.person().id());
        Officer named = heirPerson == null ? null : campaign.officers().stream()
            .filter(o -> factionId.equals(o.factionId()) && heirPerson.equals(o.person().id()))
            .filter(o -> !o.executed() && !o.isCaptured() && !o.wandering())
            .findFirst()
            .orElse(null);
        if (named != null) {
            campaign.setHeir(factionId, named.id());
            return;
        }
        Officer close = campaign.officers().stream()
            .filter(o -> factionId.equals(o.factionId()) && !o.id().equals(ruler.id()))
            .filter(o -> !o.executed() && !o.isCaptured() && !o.wandering())
            .max(Comparator.comparingInt(o -> o.loyalty() * 2 + o.stats().lead() + o.stats().cha()))
            .orElse(null);
        campaign.setHeir(factionId, close == null ? null : close.id());
    }

    private static void localize(Campaign campaign, String factionId) {
        List<City> remain = new ArrayList<>(campaign.citiesOf(factionId));
        remain.sort(Comparator.comparing(City::id));
        for (City city : remain) {
            Officer lead = localLeader(campaign, city);
            if (lead == null) {
                blankCity(campaign, city);
                continue;
            }
            String newId = "indep_" + city.id();
            int color = 0x6E7A58 ^ city.id().hashCode();
            campaign.addFaction(new Faction(newId, lead.name(), color & 0xFFFFFF, Personality.COMMANDERY, false));
            transferCity(campaign, city, newId);
            lead.setFactionId(newId);
            if (!city.id().equals(lead.cityId())) {
                lead.placeInCity(city.id(), OfficerRole.GOVERNOR);
            } else {
                lead.placeInCity(city.id(), OfficerRole.GOVERNOR);
            }
            city.setGovernorId(lead.id());
            campaign.setRuler(newId, lead.id());
            campaign.setHeir(newId, null);
            campaign.log(lead.name() + "据" + city.name() + "自立。");
        }
        campaign.setHeir(factionId, null);
        campaign.invalidateTerritory();
    }

    private static void blankCity(Campaign campaign, City city) {
        for (Officer o : List.copyOf(campaign.officersIn(city.id()))) {
            o.wander();
        }
        city.setGovernorId(null);
        for (Facility f : Facility.values()) {
            city.setSupervisor(f, null);
        }
        city.setFactionId("");
        campaign.capturedThisDecade().add(city.id());
        campaign.log(city.name() + "失去君主，成为空城。");
    }

    private static void transferCity(Campaign campaign, City city, String factionId) {
        for (Officer o : campaign.officersIn(city.id())) {
            o.setFactionId(factionId);
        }
        for (Army a : campaign.armies()) {
            if (city.id().equals(a.payCityId()) && city.factionId().equals(a.factionId())) {
                a.setFactionId(factionId);
                for (Officer o : campaign.officers()) {
                    if (a.id().equals(o.armyId())) {
                        o.setFactionId(factionId);
                    }
                }
            }
        }
        city.setFactionId(factionId);
        campaign.capturedThisDecade().add(city.id());
    }

    private static Officer localLeader(Campaign campaign, City city) {
        return campaign.officersIn(city.id()).stream()
            .filter(o -> !o.executed() && !o.isCaptured() && !o.wandering())
            .max(Comparator.comparingInt(o -> o.stats().lead() + o.stats().cha()))
            .orElse(null);
    }

    private static City homeCity(Campaign campaign, String factionId) {
        List<City> cities = campaign.citiesOf(factionId);
        return cities.isEmpty() ? null : cities.get(0);
    }
}
