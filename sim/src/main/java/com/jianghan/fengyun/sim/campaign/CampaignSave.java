package com.jianghan.fengyun.sim.campaign;

import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.ArmyStatus;
import com.jianghan.fengyun.sim.army.Formation;
import com.jianghan.fengyun.sim.army.FormationSlot;
import com.jianghan.fengyun.sim.army.Mission;
import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.army.WorkSite;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.Engines;
import com.jianghan.fengyun.sim.city.Facility;
import com.jianghan.fengyun.sim.city.TroopPool;
import com.jianghan.fengyun.sim.economy.Season;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.faction.Personality;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.OfficerRole;
import com.jianghan.fengyun.sim.officer.Person;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.Landmark;
import com.jianghan.fengyun.sim.world.Terrain;
import com.jianghan.fengyun.sim.world.WorldMap;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * 对局存档编解码（设计书第 42 节）。先按剧情重建，再叠上会变的状态。
 * 文本按行保存，末行是校验值。
 */
public final class CampaignSave {

    public static final int FORMAT = 2;
    public static final String RULE = "0.3.23";
    public static final String SCENARIO = "qunxiong";
    public static final String SCENARIO_NAME = "群雄割据 · 兴平元年六月";

    private CampaignSave() {
    }

    /** 列表用的存档摘要，不必还原整局。 */
    public record Meta(String savedAt, String scenario, String scenarioName, String playerId, String playerName,
        int year, int month, int decade) {
    }

    public static String encode(Campaign campaign, String savedAt) {
        StringBuilder b = new StringBuilder();
        line(b, "JHSAVE", FORMAT);
        line(b, "rule", RULE);
        line(b, "scenario", SCENARIO);
        line(b, "scenarioName", SCENARIO_NAME);
        line(b, "player", campaign.playerFactionId());
        line(b, "playerName", campaign.factionName(campaign.playerFactionId()));
        line(b, "saved", savedAt);
        line(b, "seed", campaign.seed());
        line(b, "year", campaign.year());
        line(b, "month", campaign.month());
        line(b, "decade", campaign.decade());
        line(b, "day", campaign.dayInDecade());
        line(b, "season", campaign.season().name());
        line(b, "rain", campaign.raining() ? 1 : 0);
        line(b, "serial", campaign.armySerial());
        for (String id : campaign.foundedIds()) {
            line(b, "founded", id);
        }
        for (Faction f : campaign.factions()) {
            line(b, "faction", f.id(), f.name(), f.colorRgb(), f.personality().name(), f.isPlayer() ? 1 : 0);
        }
        for (Map.Entry<String, String> e : campaign.rulers().entrySet()) {
            line(b, "ruler", e.getKey(), e.getValue());
        }
        for (Map.Entry<String, String> e : campaign.heirs().entrySet()) {
            line(b, "heir", e.getKey(), e.getValue());
        }
        for (Campaign.PendingCaptive pending : campaign.pendingCaptives()) {
            line(b, "pending", pending.officerId(), pending.cityId(), pending.captorFactionId(), pending.oldFactionId());
        }
        for (String id : campaign.capturedThisDecade()) {
            line(b, "captured", id);
        }
        for (String text : campaign.log()) {
            line(b, "log", text);
        }
        for (Map.Entry<String, Integer> e : campaign.relations().entrySet()) {
            line(b, "rel", e.getKey(), e.getValue());
        }
        for (Map.Entry<String, Integer> e : campaign.allianceUntil().entrySet()) {
            line(b, "ally", e.getKey(), e.getValue());
        }
        for (Map.Entry<String, Integer> e : campaign.truceUntil().entrySet()) {
            line(b, "truce", e.getKey(), e.getValue());
        }
        for (Map.Entry<String, String> e : campaign.tavernVisitors().entrySet()) {
            line(b, "tavern", e.getKey(), e.getValue());
        }
        for (String id : campaign.tavernTriedIds()) {
            line(b, "tavernTried", id);
        }
        for (String id : campaign.diplomacyUsedIds()) {
            line(b, "diplo", id);
        }
        for (String id : campaign.plotUsedIds()) {
            line(b, "plot", id);
        }
        for (String id : campaign.citySurrenderTriedIds()) {
            line(b, "surrender", id);
        }
        for (String id : campaign.skillUsedTodayIds()) {
            line(b, "skill", id);
        }
        for (Map.Entry<String, Integer> e : campaign.totalLossMap().entrySet()) {
            line(b, "loss", e.getKey(), e.getValue());
        }
        for (Map.Entry<String, Integer> e : campaign.crushLeftMap().entrySet()) {
            line(b, "crush", e.getKey(), e.getValue(), nz(campaign.crushVictor(e.getKey())));
        }
        if (campaign.pendingSurrenderFrom() != null) {
            line(b, "offer", campaign.pendingSurrenderFrom(), campaign.pendingSurrenderTo());
        }
        for (City c : campaign.cities()) {
            line(b, "city", c.id(), c.factionId(), nz(c.governorId()), c.population(), c.agriculture(), c.commerce(),
                c.loyalty(), c.gold(), c.food(), c.wall(), c.training(), c.morale(), c.recruiting() ? 1 : 0);
            StringBuilder pool = new StringBuilder("pool\t").append(esc(c.id()));
            for (TroopType t : TroopType.values()) {
                pool.append('\t').append(t.name()).append('\t').append(c.pool().ready(t))
                    .append('\t').append(c.pool().wounded(t));
            }
            b.append(pool).append('\n');
            Engines eng = c.engines();
            line(b, "eng", c.id(), eng.ram(), eng.tower(), eng.catapult());
            for (Facility f : Facility.values()) {
                String sid = c.supervisorId(f);
                if (sid != null) {
                    line(b, "sup", c.id(), f.name(), sid);
                }
            }
        }
        for (Officer o : campaign.officers()) {
            line(b, "officer", o.id(), o.factionId(), nz(o.cityId()), nz(o.armyId()), o.role().name(),
                nz(o.capturedBy()), nz(o.prisonCityId()), o.loyalty(), o.injured() ? 1 : 0,
                o.rewardedDecade(), o.recruitedDecade(), o.executed() ? 1 : 0, o.wandering() ? 1 : 0);
        }
        for (Army a : campaign.armies()) {
            line(b, "army", a.id(), a.factionId(), a.payCityId(), a.hex().q(), a.hex().r(), a.formation().name(),
                a.generalId(), nz(a.strategistId()), a.duelEnabled() ? 1 : 0, a.initialMen(), a.training(), a.morale(),
                a.fatigue(), a.food(), a.moveLeft(), a.hungryDays(), a.status().name(), a.pathIndex(),
                a.embarked() ? 1 : 0);
            Engines eng = a.engines();
            line(b, "armyeng", a.id(), eng.ram(), eng.tower(), eng.catapult());
            for (FormationSlot s : a.slots()) {
                line(b, "slot", a.id(), s.slot().name(), s.troop().name(), s.men(), s.wounded());
            }
            for (Map.Entry<SlotId, String> e : a.captains().entrySet()) {
                line(b, "captain", a.id(), e.getKey().name(), e.getValue());
            }
            for (String id : a.lieutenantIds()) {
                line(b, "lt", a.id(), id);
            }
            for (String id : a.retinueIds()) {
                line(b, "ret", a.id(), id);
            }
            StringBuilder path = new StringBuilder("path\t").append(esc(a.id()));
            for (Hex h : a.path()) {
                path.append('\t').append(h.q()).append(',').append(h.r());
            }
            b.append(path).append('\n');
            Mission m = a.mission();
            if (m != null) {
                line(b, "mission", a.id(), m.kind().name(), m.target().q(), m.target().r(), nz(m.targetArmy()),
                    m.armyStance() == null ? "" : m.armyStance().name(),
                    m.cityStance() == null ? "" : m.cityStance().name());
            }
        }
        for (WorkSite s : campaign.sites()) {
            line(b, "site", s.kind().name(), s.hex().q(), s.hex().r(), s.factionId(), s.daysDone(), s.paid() ? 1 : 0,
                s.durability(), nz(s.targetCityId()));
        }
        for (Landmark mark : campaign.map().landmarks()) {
            line(b, "mark", mark.id(), mark.stage(), nz(mark.owner()));
        }
        WorldMap map = campaign.map();
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                Hex h = WorldMap.hexAt(col, row);
                if (map.terrainAt(h) == Terrain.FORT) {
                    line(b, "hex", h.q(), h.r(), Terrain.FORT.name());
                }
            }
        }
        String body = b.toString();
        return body + "crc\t" + crc(body) + "\n";
    }

    public static Meta peek(String text) {
        Parsed p = parse(text, false);
        return new Meta(p.savedAt, p.scenario, p.scenarioName, p.playerId, p.playerName, p.year, p.month, p.decade);
    }

    public static Campaign decode(String text) {
        Parsed p = parse(text, true);
        if (!RULE.equals(p.rule)) {
            throw new IllegalArgumentException("规则版本不符: " + p.rule);
        }
        if (!SCENARIO.equals(p.scenario)) {
            throw new IllegalArgumentException("剧情无法读取: " + p.scenario);
        }
        Campaign campaign = JianghanScenario.create(p.playerId);
        campaign.restoreSeed(p.seed);
        campaign.restoreClock(p.year, p.month, p.decade, p.day, p.season, p.rain);
        campaign.restoreArmySerial(p.serial);
        campaign.restoreFounded(p.founded);
        for (Faction saved : p.factions) {
            boolean exists = campaign.factions().stream().anyMatch(f -> f.id().equals(saved.id()));
            if (exists) {
                campaign.replaceFaction(saved);
            } else {
                campaign.addFaction(saved);
            }
        }
        campaign.restoreCapturedThisDecade(p.captured);
        campaign.restoreLog(p.log);
        campaign.clearAlliances();
        for (Map.Entry<String, Integer> e : p.relations.entrySet()) {
            String[] ab = e.getKey().split("\\|", 2);
            campaign.restoreRelation(ab[0], ab[1], e.getValue());
        }
        for (Map.Entry<String, Integer> e : p.allies.entrySet()) {
            String[] ab = e.getKey().split("\\|", 2);
            campaign.setAlliance(ab[0], ab[1], e.getValue());
        }
        for (Map.Entry<String, Integer> e : p.truces.entrySet()) {
            String[] ab = e.getKey().split("\\|", 2);
            campaign.setTruce(ab[0], ab[1], e.getValue());
        }
        for (City saved : p.cities.values()) {
            City city = campaign.city(saved.id());
            city.setFactionId(saved.factionId());
            city.setGovernorId(saved.governorId());
            city.setPopulation(saved.population());
            city.setAgriculture(saved.agriculture());
            city.setCommerce(saved.commerce());
            city.setLoyalty(saved.loyalty());
            city.setGold(saved.gold());
            city.setFood(saved.food());
            city.setWall(saved.wall());
            city.setTraining(saved.training());
            city.setMorale(saved.morale());
            city.setRecruiting(saved.recruiting());
            city.setPool(saved.pool().copy());
            city.setEngines(saved.engines());
            for (Facility f : Facility.values()) {
                city.setSupervisor(f, saved.supervisorId(f));
            }
        }
        for (Officer saved : p.officers.values()) {
            Officer live = campaign.officers().stream().filter(o -> o.id().equals(saved.id())).findFirst().orElse(null);
            if (live == null) {
                Person person = campaign.person(saved.person().id());
                live = new Officer(saved.id(), person, saved.factionId(),
                    saved.cityId() != null ? saved.cityId() : campaign.cities().get(0).id(), OfficerRole.IDLE);
                campaign.addOfficer(live);
            }
            live.restoreState(saved.factionId(), saved.cityId(), saved.armyId(), saved.role(), saved.capturedBy(),
                saved.prisonCityId(), saved.loyalty(), saved.injured(), saved.rewardedDecade(), saved.recruitedDecade(),
                saved.executed(), saved.wandering());
        }
        if (!p.rulers.isEmpty()) {
            campaign.restoreRulers(p.rulers);
        }
        if (!p.heirs.isEmpty()) {
            campaign.restoreHeirs(p.heirs);
        }
        com.jianghan.fengyun.sim.officer.Loyalty.sync(campaign);
        campaign.restorePendingCaptives(p.pending);
        campaign.clearArmies();
        for (Army army : p.armies.values()) {
            campaign.addArmy(army);
        }
        campaign.sites().clear();
        campaign.sites().addAll(p.sites);
        for (Landmark mark : campaign.map().landmarks()) {
            Landmark saved = p.marks.get(mark.id());
            if (saved != null) {
                mark.restore(saved.stage(), saved.owner());
            }
        }
        Campaign fresh = JianghanScenario.create(p.playerId);
        WorldMap map = campaign.map();
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                Hex h = WorldMap.hexAt(col, row);
                map.set(h, fresh.map().terrainAt(h));
            }
        }
        for (Hex h : p.forts) {
            map.set(h, Terrain.FORT);
        }
        for (Map.Entry<String, String> e : p.tavern.entrySet()) {
            campaign.restoreTavern(e.getKey(), e.getValue());
        }
        campaign.restoreFlags(p.tavernTried, p.diplo, p.plot, p.surrender, p.skill);
        campaign.restoreWarState(p.loss, p.crush, p.crushVictor);
        if (p.offerFrom != null) {
            campaign.setPendingSurrender(p.offerFrom, p.offerTo);
        }
        campaign.invalidateTerritory();
        campaign.revalidate();
        return campaign;
    }

    private static Parsed parse(String text, boolean full) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("存档是空的");
        }
        String normalized = text.replace("\r\n", "\n");
        int crcAt = normalized.lastIndexOf("\ncrc\t");
        if (!normalized.startsWith("JHSAVE\t") || crcAt < 0) {
            throw new IllegalArgumentException("存档格式无法识别");
        }
        String body = normalized.substring(0, crcAt + 1);
        String crcLine = normalized.substring(crcAt + 1).trim();
        String[] crcParts = crcLine.split("\t");
        if (crcParts.length < 2 || crc(body) != Long.parseLong(crcParts[1])) {
            throw new IllegalArgumentException("存档校验失败");
        }
        Parsed p = new Parsed();
        Map<String, Army> armies = p.armies;
        for (String raw : body.split("\n")) {
            if (raw.isBlank()) {
                continue;
            }
            String[] t = split(raw);
            switch (t[0]) {
                case "JHSAVE" -> {
                    if (t.length < 2 || Integer.parseInt(t[1]) != FORMAT) {
                        throw new IllegalArgumentException("存档格式版本不符");
                    }
                }
                case "rule" -> p.rule = t[1];
                case "scenario" -> p.scenario = t[1];
                case "scenarioName" -> p.scenarioName = t[1];
                case "player" -> p.playerId = t[1];
                case "playerName" -> p.playerName = t[1];
                case "saved" -> p.savedAt = t[1];
                case "seed" -> p.seed = Long.parseLong(t[1]);
                case "year" -> p.year = Integer.parseInt(t[1]);
                case "month" -> p.month = Integer.parseInt(t[1]);
                case "decade" -> p.decade = Integer.parseInt(t[1]);
                case "day" -> p.day = Integer.parseInt(t[1]);
                case "season" -> p.season = Season.valueOf(t[1]);
                case "rain" -> p.rain = "1".equals(t[1]);
                case "serial" -> p.serial = Integer.parseInt(t[1]);
                default -> {
                    if (!full) {
                        break;
                    }
                    readBody(p, armies, t);
                }
            }
        }
        if (p.playerId == null || p.playerId.isEmpty()) {
            throw new IllegalArgumentException("存档缺少玩家势力");
        }
        return p;
    }

    private static void readBody(Parsed p, Map<String, Army> armies, String[] t) {
        switch (t[0]) {
            case "founded" -> p.founded.add(t[1]);
            case "faction" -> p.factions.add(new Faction(t[1], t[2], Integer.parseInt(t[3]),
                Personality.valueOf(t[4]), "1".equals(t[5])));
            case "ruler" -> p.rulers.put(t[1], t[2]);
            case "heir" -> p.heirs.put(t[1], t[2]);
            case "pending" -> p.pending.add(new Campaign.PendingCaptive(t[1], t[2], t[3], t[4]));
            case "captured" -> p.captured.add(t[1]);
            case "log" -> p.log.add(t[1]);
            case "rel" -> p.relations.put(t[1], Integer.parseInt(t[2]));
            case "ally" -> p.allies.put(t[1], Integer.parseInt(t[2]));
            case "truce" -> p.truces.put(t[1], Integer.parseInt(t[2]));
            case "tavern" -> p.tavern.put(t[1], t.length > 2 ? t[2] : "");
            case "tavernTried" -> p.tavernTried.add(t[1]);
            case "diplo" -> p.diplo.add(t[1]);
            case "plot" -> p.plot.add(t[1]);
            case "surrender" -> p.surrender.add(t[1]);
            case "skill" -> p.skill.add(t[1]);
            case "loss" -> p.loss.put(t[1], Integer.parseInt(t[2]));
            case "crush" -> {
                p.crush.put(t[1], Integer.parseInt(t[2]));
                if (t.length > 3 && !t[3].isEmpty()) {
                    p.crushVictor.put(t[1], t[3]);
                }
            }
            case "offer" -> {
                p.offerFrom = t[1];
                p.offerTo = t[2];
            }
            case "city" -> {
                City c = new City(t[1], t[1], new Hex(0, 0), t[2], com.jianghan.fengyun.sim.city.CityTier.SMALL);
                c.setGovernorId(emptyToNull(t[3]));
                c.setPopulation(Integer.parseInt(t[4]));
                c.setAgriculture(Integer.parseInt(t[5]));
                c.setCommerce(Integer.parseInt(t[6]));
                c.setLoyalty(Integer.parseInt(t[7]));
                c.setGold(Integer.parseInt(t[8]));
                c.setFood(Integer.parseInt(t[9]));
                c.setWall(Integer.parseInt(t[10]));
                c.setTraining(Integer.parseInt(t[11]));
                c.setMorale(Integer.parseInt(t[12]));
                c.setRecruiting("1".equals(t[13]));
                p.cities.put(c.id(), c);
            }
            case "pool" -> {
                City c = p.cities.get(t[1]);
                TroopPool pool = new TroopPool();
                for (int i = 2; i + 2 < t.length; i += 3) {
                    TroopType type = TroopType.valueOf(t[i]);
                    pool.setReady(type, Integer.parseInt(t[i + 1]));
                    pool.setWounded(type, Integer.parseInt(t[i + 2]));
                }
                c.setPool(pool);
            }
            case "eng" -> p.cities.get(t[1]).setEngines(new Engines(
                Integer.parseInt(t[2]), Integer.parseInt(t[3]), Integer.parseInt(t[4])));
            case "sup" -> p.cities.get(t[1]).setSupervisor(Facility.valueOf(t[2]), t[3]);
            case "officer" -> {
                String id = t[1];
                String personId = id.startsWith("o_") ? id.substring(2) : id;
                Person stub = Person.of(personId, personId, new com.jianghan.fengyun.sim.officer.Stats5(50, 50, 50, 50, 50),
                    com.jianghan.fengyun.sim.officer.Specialty.NONE);
                Officer o = new Officer(id, stub, t[2], emptyToNull(t[3]) == null ? "xiaopei" : t[3], OfficerRole.IDLE);
                o.restoreState(t[2], emptyToNull(t[3]), emptyToNull(t[4]), OfficerRole.valueOf(t[5]),
                    emptyToNull(t[6]), emptyToNull(t[7]), Integer.parseInt(t[8]), "1".equals(t[9]),
                    Integer.parseInt(t[10]), Integer.parseInt(t[11]),
                    t.length > 12 && "1".equals(t[12]), t.length > 13 && "1".equals(t[13]));
                p.officers.put(id, o);
            }
            case "army" -> {
                Army a = new Army(t[1], t[2], t[3], new Hex(Integer.parseInt(t[4]), Integer.parseInt(t[5])),
                    Formation.valueOf(t[6]), t[7]);
                a.setStrategistId(emptyToNull(t[8]));
                a.setDuelEnabled("1".equals(t[9]));
                a.setInitialMen(Integer.parseInt(t[10]));
                a.setTraining(Integer.parseInt(t[11]));
                a.setMorale(Integer.parseInt(t[12]));
                a.setFatigue(Integer.parseInt(t[13]));
                a.setFood(Integer.parseInt(t[14]));
                a.setMoveLeft(Integer.parseInt(t[15]));
                a.setHungryDays(Integer.parseInt(t[16]));
                a.setStatus(ArmyStatus.valueOf(t[17]));
                a.restorePath(List.of(), Integer.parseInt(t[18]));
                if (t.length > 19) {
                    a.setEmbarked("1".equals(t[19]));
                }
                armies.put(a.id(), a);
            }
            case "armyeng" -> armies.get(t[1]).setEngines(new Engines(
                Integer.parseInt(t[2]), Integer.parseInt(t[3]), Integer.parseInt(t[4])));
            case "slot" -> armies.get(t[1]).slots().add(new FormationSlot(
                SlotId.valueOf(t[2]), TroopType.valueOf(t[3]), Integer.parseInt(t[4]), Integer.parseInt(t[5])));
            case "captain" -> armies.get(t[1]).setCaptain(SlotId.valueOf(t[2]), t[3]);
            case "lt" -> armies.get(t[1]).lieutenantIds().add(t[2]);
            case "ret" -> armies.get(t[1]).retinueIds().add(t[2]);
            case "path" -> {
                List<Hex> path = new ArrayList<>();
                for (int i = 2; i < t.length; i++) {
                    path.add(hex(t[i]));
                }
                Army a = armies.get(t[1]);
                a.restorePath(path, a.pathIndex());
            }
            case "mission" -> {
                Hex target = new Hex(Integer.parseInt(t[3]), Integer.parseInt(t[4]));
                String targetArmy = emptyToNull(t[5]);
                Mission.ArmyStance armyStance = t.length > 6 && !t[6].isEmpty() ? Mission.ArmyStance.valueOf(t[6]) : null;
                Mission.CityStance cityStance = t.length > 7 && !t[7].isEmpty() ? Mission.CityStance.valueOf(t[7]) : null;
                armies.get(t[1]).setMission(new Mission(Mission.MissionKind.valueOf(t[2]), target, targetArmy,
                    armyStance, cityStance));
            }
            case "site" -> {
                WorkSite s = new WorkSite(WorkSite.Kind.valueOf(t[1]), new Hex(Integer.parseInt(t[2]), Integer.parseInt(t[3])),
                    t[4]);
                s.restore(Integer.parseInt(t[5]), "1".equals(t[6]), Integer.parseInt(t[7]));
                if (t.length > 8) {
                    s.setTargetCityId(emptyToNull(t[8]));
                }
                p.sites.add(s);
            }
            case "mark" -> {
                Landmark mark = new Landmark(t[1], t[1], Landmark.Kind.SITE, false, new Hex(0, 0));
                mark.restore(Integer.parseInt(t[2]), emptyToNull(t[3]));
                p.marks.put(t[1], mark);
            }
            case "hex" -> p.forts.add(new Hex(Integer.parseInt(t[1]), Integer.parseInt(t[2])));
            default -> {
            }
        }
    }

    private static Hex hex(String text) {
        String[] p = text.split(",");
        return new Hex(Integer.parseInt(p[0]), Integer.parseInt(p[1]));
    }

    private static String[] split(String line) {
        String[] raw = line.split("\t", -1);
        String[] out = new String[raw.length];
        for (int i = 0; i < raw.length; i++) {
            out[i] = unesc(raw[i]);
        }
        return out;
    }

    private static void line(StringBuilder b, Object... parts) {
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                b.append('\t');
            }
            b.append(esc(String.valueOf(parts[i])));
        }
        b.append('\n');
    }

    private static String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "");
    }

    private static String unesc(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                b.append(n == 't' ? '\t' : n == 'n' ? '\n' : n);
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    private static long crc(String body) {
        CRC32 crc = new CRC32();
        crc.update(body.getBytes(StandardCharsets.UTF_8));
        return crc.getValue();
    }

    private static final class Parsed {
        String rule = "";
        String scenario = "";
        String scenarioName = SCENARIO_NAME;
        String playerId = "";
        String playerName = "";
        String savedAt = "";
        long seed = 20260101L;
        int year;
        int month;
        int decade;
        int day;
        Season season = Season.SUMMER;
        boolean rain;
        int serial;
        final List<String> founded = new ArrayList<>();
        final List<Faction> factions = new ArrayList<>();
        final Map<String, String> rulers = new LinkedHashMap<>();
        final Map<String, String> heirs = new LinkedHashMap<>();
        final List<Campaign.PendingCaptive> pending = new ArrayList<>();
        final List<String> captured = new ArrayList<>();
        final List<String> log = new ArrayList<>();
        final Map<String, Integer> relations = new LinkedHashMap<>();
        final Map<String, Integer> allies = new LinkedHashMap<>();
        final Map<String, Integer> truces = new LinkedHashMap<>();
        final Map<String, String> tavern = new LinkedHashMap<>();
        final List<String> tavernTried = new ArrayList<>();
        final List<String> diplo = new ArrayList<>();
        final List<String> plot = new ArrayList<>();
        final List<String> surrender = new ArrayList<>();
        final List<String> skill = new ArrayList<>();
        final Map<String, Integer> loss = new LinkedHashMap<>();
        final Map<String, Integer> crush = new LinkedHashMap<>();
        final Map<String, String> crushVictor = new LinkedHashMap<>();
        String offerFrom;
        String offerTo;
        final Map<String, City> cities = new LinkedHashMap<>();
        final Map<String, Officer> officers = new LinkedHashMap<>();
        final Map<String, Army> armies = new LinkedHashMap<>();
        final List<WorkSite> sites = new ArrayList<>();
        final Map<String, Landmark> marks = new LinkedHashMap<>();
        final List<Hex> forts = new ArrayList<>();
    }
}
