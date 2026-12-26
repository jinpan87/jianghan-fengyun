package com.jianghan.fengyun.sim.campaign;

import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.economy.CityEconomy;
import com.jianghan.fengyun.sim.economy.CityTurnPreview;
import com.jianghan.fengyun.sim.economy.Season;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.officer.Job;
import com.jianghan.fengyun.sim.officer.Loyalty;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.OfficerRole;
import com.jianghan.fengyun.sim.officer.Person;
import com.jianghan.fengyun.sim.officer.Surnames;
import com.jianghan.fengyun.sim.world.EdgeKind;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.world.Terrain;
import com.jianghan.fengyun.sim.world.Territory;
import com.jianghan.fengyun.sim.world.WorldMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * 一局游戏的世界状态：地图、势力、城池、武将。
 * 创建时就校验引用与归属，不合法的数据直接报错，不带病运行。
 */
public final class Campaign {

    private final String name;
    private final WorldMap map;
    private final Map<String, Faction> factions = new LinkedHashMap<>();
    private final Map<String, City> cities = new LinkedHashMap<>();
    private final Map<String, Person> people = new LinkedHashMap<>();
    private final Map<String, Officer> officers = new LinkedHashMap<>();
    private Season season;
    private int decade;
    private int dayInDecade;
    private int year = 208;
    private int month;
    private boolean raining;
    private long seed = 20260101L;
    private final List<Army> armies = new ArrayList<>();
    private final Set<String> founded = new HashSet<>();
    private final List<String> log = new ArrayList<>();
    private int armySerial;
    private final Set<String> capturedThisDecade = new HashSet<>();
    private final List<com.jianghan.fengyun.sim.army.WorkSite> sites = new ArrayList<>();
    private Territory territory;
    private final Map<String, Integer> relations = new HashMap<>();
    private final Map<String, Integer> allianceUntil = new HashMap<>();
    private final Map<String, Integer> truceUntil = new HashMap<>();
    private final Map<String, String> tavern = new HashMap<>();
    private final Set<String> tavernTried = new HashSet<>();
    private final Set<String> diplomacyUsed = new HashSet<>();
    private final Set<String> plotUsed = new HashSet<>();
    private final Set<String> citySurrenderTried = new HashSet<>();
    private final Set<String> skillUsedToday = new HashSet<>();
    private final Map<String, Integer> totalLoss = new HashMap<>();
    private final Map<String, Integer> decadeLoss = new HashMap<>();
    private final Map<String, Integer> decadeStartMen = new HashMap<>();
    private final Map<String, Integer> crushLeft = new HashMap<>();
    private final Map<String, String> crushVictor = new HashMap<>();
    private int decadeFightLoss;
    private boolean cityFellThisDecade;
    private String pendingSurrenderFrom;
    private String pendingSurrenderTo;
    private final Map<String, String> rulers = new LinkedHashMap<>();
    private final Map<String, String> heirs = new LinkedHashMap<>();
    private final List<PendingCaptive> pendingCaptives = new ArrayList<>();

    /** 攻城后等待玩家处置的俘虏。 */
    public record PendingCaptive(String officerId, String cityId, String captorFactionId, String oldFactionId) {
    }

    public Campaign(
        String name,
        WorldMap map,
        List<Faction> factions,
        List<City> cities,
        List<Person> people,
        List<Officer> officers,
        Season season,
        int decade
    ) {
        this(name, map, factions, cities, people, officers, season, decade, 208, season.ordinal() * 3 + 1);
    }

    public Campaign(
        String name,
        WorldMap map,
        List<Faction> factions,
        List<City> cities,
        List<Person> people,
        List<Officer> officers,
        Season season,
        int decade,
        int year,
        int month
    ) {
        this.name = name;
        this.map = map;
        this.season = season;
        this.decade = decade;
        this.year = year;
        this.month = month;
        factions.forEach(f -> putUnique(this.factions, f.id(), f, "势力"));
        cities.forEach(c -> putUnique(this.cities, c.id(), c, "城池"));
        people.forEach(p -> putUnique(this.people, p.id(), p, "人物"));
        officers.forEach(o -> putUnique(this.officers, o.id(), o, "武将"));
        validate();
        initRelations();
        initRulers();
        initHeirs();
        Loyalty.sync(this);
        refreshTaverns();
    }

    private void initRulers() {
        rulers.clear();
        for (Faction f : factions.values()) {
            Officer named = officers.values().stream()
                .filter(o -> f.id().equals(o.factionId()) && f.name().equals(o.name()))
                .findFirst()
                .orElse(null);
            if (named != null) {
                rulers.put(f.id(), named.id());
            }
        }
    }

    private void initHeirs() {
        heirs.clear();
        for (Map.Entry<String, String> e : rulers.entrySet()) {
            Officer ruler = officers.get(e.getValue());
            if (ruler == null) {
                continue;
            }
            String heirPerson = designatedHeirPerson(ruler.person().id());
            if (heirPerson == null) {
                continue;
            }
            officers.values().stream()
                .filter(o -> e.getKey().equals(o.factionId()) && heirPerson.equals(o.person().id()))
                .findFirst()
                .ifPresent(heir -> heirs.put(e.getKey(), heir.id()));
        }
    }

    /** 剧本指定的继承人：有儿子用儿子，否则用最亲近的大将。 */
    public static String designatedHeirPerson(String rulerPersonId) {
        return switch (rulerPersonId) {
            case "p_mateng" -> "p_machao";
            case "p_liubei" -> "p_guanyu";
            case "p_sunce" -> "p_zhouyu";
            case "p_caocao" -> "p_xiahoudun";
            case "p_yuanshao" -> "p_cao_6";
            case "p_lvbu" -> "p_zhangliao";
            case "p_gongsunzan" -> "p_zhaoyun";
            case "p_liubiao" -> "p_liu_4";
            case "p_liuyao" -> "p_taishici";
            default -> null;
        };
    }

    public long seed() {
        return seed;
    }

    /** 读档时恢复随机种子。 */
    public void restoreSeed(long seed) {
        this.seed = seed;
    }

    /** 读档时恢复年月旬、天气。不重新抽签。 */
    public void restoreClock(int year, int month, int decade, int dayInDecade, Season season, boolean raining) {
        this.year = year;
        this.month = month;
        this.decade = decade;
        this.dayInDecade = dayInDecade;
        this.season = season;
        this.raining = raining;
    }

    /** 当前玩家势力 id。 */
    public String playerFactionId() {
        for (Faction f : factions.values()) {
            if (f.isPlayer()) {
                return f.id();
            }
        }
        return "";
    }

    public int armySerial() {
        return armySerial;
    }

    public void restoreArmySerial(int armySerial) {
        this.armySerial = armySerial;
    }

    /** 含已解散部队，存档只写仍在野外的。 */
    public List<Army> allArmies() {
        return armies;
    }

    public void clearArmies() {
        armies.clear();
    }

    public Set<String> foundedIds() {
        return founded;
    }

    public void restoreFounded(java.util.Collection<String> ids) {
        founded.clear();
        founded.addAll(ids);
    }

    public void restoreLog(List<String> lines) {
        log.clear();
        log.addAll(lines);
        while (log.size() > 80) {
            log.remove(log.size() - 1);
        }
    }

    public void restoreCapturedThisDecade(java.util.Collection<String> ids) {
        capturedThisDecade.clear();
        capturedThisDecade.addAll(ids);
    }

    public Map<String, Integer> relations() {
        return relations;
    }

    public Map<String, Integer> allianceUntil() {
        return allianceUntil;
    }

    public Map<String, Integer> truceUntil() {
        return truceUntil;
    }

    public void restoreRelation(String a, String b, int value) {
        relations.put(pair(a, b), value);
    }

    public Map<String, String> tavernVisitors() {
        return tavern;
    }

    public void restoreTavern(String cityId, String personId) {
        if (personId == null || personId.isEmpty()) {
            tavern.remove(cityId);
        } else {
            tavern.put(cityId, personId);
        }
    }

    public Set<String> tavernTriedIds() {
        return tavernTried;
    }

    public Set<String> diplomacyUsedIds() {
        return diplomacyUsed;
    }

    public Set<String> plotUsedIds() {
        return plotUsed;
    }

    public Set<String> citySurrenderTriedIds() {
        return citySurrenderTried;
    }

    public Set<String> skillUsedTodayIds() {
        return skillUsedToday;
    }

    public void restoreFlags(
        java.util.Collection<String> tavernTried,
        java.util.Collection<String> diplomacyUsed,
        java.util.Collection<String> plotUsed,
        java.util.Collection<String> citySurrenderTried,
        java.util.Collection<String> skillUsedToday
    ) {
        this.tavernTried.clear();
        this.tavernTried.addAll(tavernTried);
        this.diplomacyUsed.clear();
        this.diplomacyUsed.addAll(diplomacyUsed);
        this.plotUsed.clear();
        this.plotUsed.addAll(plotUsed);
        this.citySurrenderTried.clear();
        this.citySurrenderTried.addAll(citySurrenderTried);
        this.skillUsedToday.clear();
        this.skillUsedToday.addAll(skillUsedToday);
    }

    public void clearAlliances() {
        allianceUntil.clear();
        truceUntil.clear();
    }

    /** 读档后复查城池与武将引用。 */
    public void revalidate() {
        validate();
    }

    private static <T> void putUnique(Map<String, T> into, String id, T value, String kind) {
        if (into.put(id, value) != null) {
            throw new IllegalArgumentException(kind + " id 重复: " + id);
        }
    }

    private void validate() {
        List<Hex> used = new ArrayList<>();
        for (City c : cities.values()) {
            if (!blank(c.factionId()) && !factions.containsKey(c.factionId())) {
                throw new IllegalStateException(c.name() + " 的归属势力不存在: " + c.factionId());
            }
            if (!map.contains(c.hex())) {
                throw new IllegalStateException(c.name() + " 不在地图范围内: " + c.hex());
            }
            if (used.contains(c.hex())) {
                throw new IllegalStateException("两座城池占用了同一格: " + c.hex());
            }
            used.add(c.hex());
            c.validate();
            if (c.governorId() != null) {
                Officer g = officers.get(c.governorId());
                if (g == null) {
                    throw new IllegalStateException(c.name() + " 的太守不存在: " + c.governorId());
                }
                if (!c.id().equals(g.cityId())) {
                    throw new IllegalStateException("太守必须在本城任职: " + c.name() + " / " + g.name());
                }
                if (g.role() != OfficerRole.GOVERNOR) {
                    throw new IllegalStateException(g.name() + " 不是太守岗位");
                }
            }
        }
        for (Officer o : officers.values()) {
            if (!people.containsKey(o.person().id())) {
                throw new IllegalStateException("武将引用了不存在的人物: " + o.person().id());
            }
            if (!o.executed() && !factions.containsKey(o.factionId())) {
                throw new IllegalStateException(o.name() + " 的势力不存在: " + o.factionId());
            }
            if (o.cityId() != null) {
                City c = cities.get(o.cityId());
                if (c == null) {
                    throw new IllegalStateException(o.name() + " 所在城不存在: " + o.cityId());
                }
                if (!c.factionId().equals(o.factionId())) {
                    throw new IllegalStateException(o.name() + " 与所在城 " + c.name() + " 不属同一势力");
                }
            }
        }
    }

    public String name() {
        return name;
    }

    public WorldMap map() {
        return map;
    }

    public Season season() {
        return season;
    }

    /** 当前旬序，从 1 开始。 */
    public int decade() {
        return decade;
    }

    /** 旬内第几日，0 表示旬初尚未开始行动，战事推进后为 1–10。 */
    public int dayInDecade() {
        return dayInDecade;
    }

    public void setDayInDecade(int day) {
        this.dayInDecade = day;
    }

    public int year() {
        return year;
    }

    public int month() {
        return month;
    }

    /** 本旬是否下雨（旬初按季节抽签，整旬不变）。 */
    public boolean raining() {
        return raining;
    }

    /**
     * 进入下一旬：三旬一月、十二月一年，季节随月份变化，旬初重新抽天气。
     */
    public void advanceDecade() {
        decade++;
        dayInDecade = 0;
        if ((decade - 1) % 3 == 0 && decade > 1) {
            month++;
            if (month > 12) {
                month = 1;
                year++;
            }
        }
        season = Season.ofMonth(month);
        double rate = switch (season) {
            case SPRING -> 0.25;
            case SUMMER -> 0.35;
            case AUTUMN -> 0.20;
            case WINTER -> 0.10;
        };
        double t = ((seed * 1103515245L + decade * 12345L) & 0xFFFFFFFFL) / (double) 0xFFFFFFFFL;
        raining = t < rate;
    }

    /** 旬初：同盟停战到期、受伤痊愈、酒馆刷新、本旬行动次数清零。 */
    public void beginDecade() {
        allianceUntil.entrySet().removeIf(e -> e.getValue() < decade);
        truceUntil.entrySet().removeIf(e -> e.getValue() < decade);
        for (Officer o : officers.values()) {
            o.setInjured(false);
        }
        tavernTried.clear();
        diplomacyUsed.clear();
        plotUsed.clear();
        citySurrenderTried.clear();
        skillUsedToday.clear();
        crushLeft.replaceAll((id, left) -> left - 1);
        crushLeft.entrySet().removeIf(e -> e.getValue() <= 0);
        crushVictor.keySet().removeIf(id -> !crushLeft.containsKey(id));
        refreshTaverns();
    }

    public void clearDailyCombat() {
        skillUsedToday.clear();
    }

    public boolean markSkillUsed(String officerId) {
        return skillUsedToday.add(officerId);
    }

    public boolean skillUsed(String officerId) {
        return skillUsedToday.contains(officerId);
    }

    // ------------------------------------------------------------------ 军队与建国

    /** 在野外的军队（不含已解散的）。 */
    public List<Army> armies() {
        return armies.stream().filter(Army::active).toList();
    }

    /** 行军路线：城池格除终点外都当作障碍，避免穿城。 */
    public List<Hex> findRoute(Hex from, Hex to, java.util.Collection<com.jianghan.fengyun.sim.army.TroopType> troops, boolean rain) {
        return findRoute(from, to, troops, rain, null, false);
    }

    /** 同上，并计入该势力已建成渡口带来的上下船。 */
    public List<Hex> findRoute(Hex from, Hex to, java.util.Collection<com.jianghan.fengyun.sim.army.TroopType> troops,
        boolean rain, String factionId) {
        return findRoute(from, to, troops, rain, factionId,
            com.jianghan.fengyun.sim.army.Marching.openWater(map, from));
    }

    /** 带出发时乘船状态的行军路线。 */
    public List<Hex> findRoute(Hex from, Hex to, java.util.Collection<com.jianghan.fengyun.sim.army.TroopType> troops,
        boolean rain, String factionId, boolean embarked) {
        return com.jianghan.fengyun.sim.army.Marching.findPath(map, from, to, troops, rain,
            h -> cityAt(h).isPresent(), h -> hasFerry(h), embarked);
    }

    // ------------------------------------------------------------------ 工事与辖区

    /** 野外工事（营垒、渡口），含施工中的。 */
    public List<com.jianghan.fengyun.sim.army.WorkSite> sites() {
        return sites;
    }

    public Optional<com.jianghan.fengyun.sim.army.WorkSite> siteAt(Hex hex, com.jianghan.fengyun.sim.army.WorkSite.Kind kind) {
        return sites.stream().filter(s -> s.kind() == kind && s.hex().equals(hex)).findFirst();
    }

    /** 该格有该势力已建成的营垒。 */
    public boolean hasCamp(String factionId, Hex hex) {
        return sites.stream().anyMatch(s -> s.done() && s.factionId().equals(factionId)
            && s.kind() == com.jianghan.fengyun.sim.army.WorkSite.Kind.CAMP && s.hex().equals(hex));
    }

    /** 该格有该势力已建成的渡口。 */
    public boolean hasFerry(String factionId, Hex hex) {
        return sites.stream().anyMatch(s -> s.done() && s.factionId().equals(factionId)
            && s.kind() == com.jianghan.fengyun.sim.army.WorkSite.Kind.FERRY && s.hex().equals(hex));
    }

    /** 该格有已建成的渡口。 */
    public boolean hasFerry(Hex hex) {
        return sites.stream().anyMatch(s -> s.done()
            && s.kind() == com.jianghan.fengyun.sim.army.WorkSite.Kind.FERRY && s.hex().equals(hex));
    }

    /** 该格有可屯兵的营垒或据点工事。 */
    public boolean hasGarrisonWork(Hex hex) {
        return sites.stream().anyMatch(s -> s.done() && s.kind().garrison() && s.hex().equals(hex) && s.durability() > 0);
    }

    /** 只有渡口、没有屯兵工事的格子不能停留。 */
    public boolean ferryCannotStation(Hex hex) {
        return hasFerry(hex) && !hasGarrisonWork(hex);
    }

    /** 该格上己方仍在的屯兵工事。 */
    public java.util.Optional<com.jianghan.fengyun.sim.army.WorkSite> garrisonWork(String factionId, Hex hex) {
        return sites.stream().filter(s -> s.done() && s.kind().garrison() && s.durability() > 0
            && s.factionId().equals(factionId) && s.hex().equals(hex)).findFirst();
    }

    /** 当前势力辖区；城池易主后重算。 */
    public Territory territory() {
        if (territory == null) {
            territory = Territory.compute(map, new ArrayList<>(cities.values()));
        }
        return territory;
    }

    public void invalidateTerritory() {
        territory = null;
    }

    /** 陆格紧邻大河、湖面或大河边。 */
    public boolean isRiverbank(Hex hex) {
        if (!map.contains(hex) || map.sailable(hex) || map.terrainAt(hex) == Terrain.WATER) {
            return false;
        }
        for (Hex n : HexMath.neighbors(hex)) {
            if (!map.contains(n)) {
                continue;
            }
            if (map.sailable(n)) {
                return true;
            }
            if (map.edgeBetween(hex, n).map(e -> e.kind() == EdgeKind.GREAT_RIVER).orElse(false)) {
                return true;
            }
        }
        return false;
    }

    public void addArmy(Army army) {
        armies.add(army);
    }

    public Optional<Army> armyAt(Hex hex) {
        return armies.stream().filter(a -> a.active() && a.hex().equals(hex)).findFirst();
    }

    public Army army(String id) {
        return armies.stream().filter(a -> a.id().equals(id)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("军队不存在: " + id));
    }

    public String nextArmyId() {
        return "army" + (++armySerial);
    }

    /** 本旬易主的城池 id，旬末收入记 0。 */
    public Set<String> capturedThisDecade() {
        return capturedThisDecade;
    }

    /** 全部有主城池归同一势力时返回该势力 id。空白城不挡住统一。 */
    public String unifier() {
        String owner = null;
        for (City c : cities.values()) {
            if (blank(c.factionId())) {
                continue;
            }
            if (owner == null) {
                owner = c.factionId();
            } else if (!owner.equals(c.factionId())) {
                return null;
            }
        }
        return owner;
    }

    public void snapshotDecadeMen() {
        decadeStartMen.clear();
        decadeLoss.clear();
        decadeFightLoss = 0;
        cityFellThisDecade = false;
        for (Faction f : factions.values()) {
            decadeStartMen.put(f.id(), totalMen(f.id()));
            decadeLoss.put(f.id(), 0);
        }
    }

    public void addBattleLoss(String factionId, int men) {
        if (blank(factionId) || men <= 0) {
            return;
        }
        decadeLoss.merge(factionId, men, Integer::sum);
        totalLoss.merge(factionId, men, Integer::sum);
        decadeFightLoss += men;
    }

    public int totalLoss(String factionId) {
        return totalLoss.getOrDefault(factionId, 0);
    }

    public int decadeLoss(String factionId) {
        return decadeLoss.getOrDefault(factionId, 0);
    }

    public int decadeStartMen(String factionId) {
        return decadeStartMen.getOrDefault(factionId, totalMen(factionId));
    }

    public int decadeFightLoss() {
        return decadeFightLoss;
    }

    public void markCityFell() {
        cityFellThisDecade = true;
    }

    public boolean cityFellThisDecade() {
        return cityFellThisDecade;
    }

    public boolean majorBattleThisDecade() {
        return decadeFightLoss >= 2000 || cityFellThisDecade;
    }

    public boolean crushed(String factionId) {
        return crushLeft.getOrDefault(factionId, 0) > 0;
    }

    public int crushLeft(String factionId) {
        return crushLeft.getOrDefault(factionId, 0);
    }

    public String crushVictor(String factionId) {
        return crushVictor.get(factionId);
    }

    public void markCrush(String factionId, String victor, int decades) {
        crushLeft.put(factionId, Math.max(1, decades));
        if (victor != null) {
            crushVictor.put(factionId, victor);
        }
    }

    public void clearCrush(String factionId) {
        crushLeft.remove(factionId);
        crushVictor.remove(factionId);
    }

    public Map<String, Integer> totalLossMap() {
        return totalLoss;
    }

    public Map<String, Integer> decadeLossMap() {
        return decadeLoss;
    }

    public Map<String, Integer> crushLeftMap() {
        return crushLeft;
    }

    public Map<String, String> crushVictorMap() {
        return crushVictor;
    }

    public void restoreWarState(
        Map<String, Integer> totalLoss, Map<String, Integer> crushLeft, Map<String, String> crushVictor
    ) {
        this.totalLoss.clear();
        this.totalLoss.putAll(totalLoss);
        this.crushLeft.clear();
        this.crushLeft.putAll(crushLeft);
        this.crushVictor.clear();
        this.crushVictor.putAll(crushVictor);
    }

    public String pendingSurrenderFrom() {
        return pendingSurrenderFrom;
    }

    public String pendingSurrenderTo() {
        return pendingSurrenderTo;
    }

    public void setPendingSurrender(String from, String to) {
        pendingSurrenderFrom = from;
        pendingSurrenderTo = to;
    }

    public void clearPendingSurrender() {
        pendingSurrenderFrom = null;
        pendingSurrenderTo = null;
    }

    private int totalMen(String factionId) {
        int n = 0;
        for (City c : citiesOf(factionId)) {
            n += c.pool().totalReady();
        }
        for (Army a : armies) {
            if (a.active() && a.factionId().equals(factionId)) {
                n += a.men();
            }
        }
        return n;
    }

    public boolean isFounded(String factionId) {
        return founded.contains(factionId);
    }

    /** 建国：此后该势力的军旗写国名而不是主将的姓。 */
    public void found(String factionId) {
        faction(factionId);
        founded.add(factionId);
    }

    /** 战报，最新的在前，最多保留 80 条。 */
    public List<String> log() {
        return Collections.unmodifiableList(log);
    }

    public void log(String text) {
        log.add(0, text);
        if (log.size() > 80) {
            log.remove(log.size() - 1);
        }
    }

    /** 军旗上的字：建国后是国名，建国前是主将的姓。 */
    public String bannerText(Army army) {
        if (isFounded(army.factionId())) {
            return faction(army.factionId()).name();
        }
        return Surnames.of(officer(army.generalId()).name());
    }

    public List<Faction> factions() {
        return Collections.unmodifiableList(new ArrayList<>(factions.values()));
    }

    public void addFaction(Faction faction) {
        putUnique(factions, faction.id(), faction, "势力");
        decadeStartMen.putIfAbsent(faction.id(), 0);
        decadeLoss.putIfAbsent(faction.id(), 0);
        totalLoss.putIfAbsent(faction.id(), 0);
        for (Faction other : factions.values()) {
            if (!other.id().equals(faction.id())) {
                relations.putIfAbsent(pair(faction.id(), other.id()), 25);
            }
        }
    }

    public void replaceFaction(Faction faction) {
        if (!factions.containsKey(faction.id())) {
            throw new IllegalArgumentException("势力不存在: " + faction.id());
        }
        factions.put(faction.id(), faction);
    }

    public String rulerId(String factionId) {
        return rulers.get(factionId);
    }

    public void setRuler(String factionId, String officerId) {
        faction(factionId);
        officer(officerId);
        rulers.put(factionId, officerId);
    }

    public boolean isRuler(Officer officer) {
        return officer != null && officer.id().equals(rulers.get(officer.factionId()));
    }

    public Map<String, String> rulers() {
        return Collections.unmodifiableMap(rulers);
    }

    public void restoreRulers(Map<String, String> saved) {
        rulers.clear();
        rulers.putAll(saved);
    }

    public String heirId(String factionId) {
        return heirs.get(factionId);
    }

    public void setHeir(String factionId, String officerId) {
        if (officerId == null) {
            heirs.remove(factionId);
        } else {
            heirs.put(factionId, officerId);
        }
    }

    public Map<String, String> heirs() {
        return Collections.unmodifiableMap(heirs);
    }

    public void restoreHeirs(Map<String, String> saved) {
        heirs.clear();
        heirs.putAll(saved);
    }

    public List<PendingCaptive> pendingCaptives() {
        return Collections.unmodifiableList(pendingCaptives);
    }

    public void addPendingCaptive(PendingCaptive pending) {
        pendingCaptives.add(pending);
    }

    public void removePendingCaptive(String officerId) {
        pendingCaptives.removeIf(p -> p.officerId().equals(officerId));
    }

    public void restorePendingCaptives(List<PendingCaptive> saved) {
        pendingCaptives.clear();
        pendingCaptives.addAll(saved);
    }

    public boolean hasPlayerPendingCaptives() {
        return pendingCaptives.stream().anyMatch(p -> playerOwns(p.captorFactionId()));
    }

    public List<City> cities() {
        return Collections.unmodifiableList(new ArrayList<>(cities.values()));
    }

    public List<Officer> officers() {
        return Collections.unmodifiableList(new ArrayList<>(officers.values()));
    }

    public List<Person> people() {
        return Collections.unmodifiableList(new ArrayList<>(people.values()));
    }

    public Person person(String id) {
        return require(people, id, "人物");
    }

    public void addPerson(Person person) {
        putUnique(people, person.id(), person, "人物");
    }

    public void addOfficer(Officer officer) {
        putUnique(officers, officer.id(), officer, "武将");
        if (!people.containsKey(officer.person().id())) {
            people.put(officer.person().id(), officer.person());
        }
    }

    public Optional<Officer> officerOfPerson(String personId) {
        return officers.values().stream().filter(o -> o.person().id().equals(personId)).findFirst();
    }

    public boolean isFree(String personId) {
        return officerOfPerson(personId).isEmpty();
    }

    public Optional<Person> tavernVisitor(String cityId) {
        String id = tavern.get(cityId);
        return id == null ? Optional.empty() : Optional.ofNullable(people.get(id));
    }

    public void clearTavern(String cityId) {
        tavern.remove(cityId);
    }

    public boolean tavernTried(String cityId) {
        return tavernTried.contains(cityId);
    }

    public void markTavernTried(String cityId) {
        tavernTried.add(cityId);
    }

    public boolean diplomacyUsed(String factionId) {
        return diplomacyUsed.contains(factionId);
    }

    public void markDiplomacy(String factionId) {
        diplomacyUsed.add(factionId);
    }

    public boolean plotUsed(String factionId) {
        return plotUsed.contains(factionId);
    }

    public void markPlot(String factionId) {
        plotUsed.add(factionId);
    }

    public boolean citySurrenderTried(String cityId) {
        return citySurrenderTried.contains(cityId);
    }

    public void markCitySurrender(String cityId) {
        citySurrenderTried.add(cityId);
    }

    public int relation(String a, String b) {
        return relations.getOrDefault(pair(a, b), 25);
    }

    public void addRelation(String a, String b, int delta) {
        relations.put(pair(a, b), Math.max(0, Math.min(100, relation(a, b) + delta)));
    }

    public void setAlliance(String a, String b, int untilDecade) {
        allianceUntil.put(pair(a, b), untilDecade);
        truceUntil.remove(pair(a, b));
    }

    public void setTruce(String a, String b, int untilDecade) {
        truceUntil.put(pair(a, b), untilDecade);
    }

    public boolean alliedOrTruce(String a, String b) {
        String k = pair(a, b);
        Integer ally = allianceUntil.get(k);
        Integer truce = truceUntil.get(k);
        return (ally != null && ally >= decade) || (truce != null && truce >= decade);
    }

    /** 两势力当前是否可以互相攻击。 */
    public boolean hostile(String a, String b) {
        if (blank(a) && blank(b)) {
            return false;
        }
        if (blank(a) || blank(b)) {
            return a != null && b != null;
        }
        return !a.equals(b) && !alliedOrTruce(a, b);
    }

    private void initRelations() {
        List<Faction> list = new ArrayList<>(factions.values());
        for (int i = 0; i < list.size(); i++) {
            for (int j = i + 1; j < list.size(); j++) {
                relations.put(pair(list.get(i).id(), list.get(j).id()), 25);
            }
        }
    }

    private void refreshTaverns() {
        Set<String> used = new HashSet<>(tavern.values());
        List<City> order = new ArrayList<>(cities.values());
        order.sort((a, b) -> {
            boolean ae = officersIn(a.id()).isEmpty();
            boolean be = officersIn(b.id()).isEmpty();
            if (ae != be) {
                return ae ? 1 : -1;
            }
            return a.id().compareTo(b.id());
        });
        for (City city : order) {
            String cur = tavern.get(city.id());
            if (cur != null && isFree(cur)) {
                continue;
            }
            tavern.remove(city.id());
            used.remove(cur);
            Person pick = null;
            double best = 2;
            for (Person p : people.values()) {
                if (!isFree(p.id()) || used.contains(p.id())) {
                    continue;
                }
                double r = Dice.roll(this, "tavernPick|" + city.id() + "|" + p.id());
                if (r < best) {
                    best = r;
                    pick = p;
                }
            }
            if (pick != null) {
                tavern.put(city.id(), pick.id());
                used.add(pick.id());
            }
        }
    }

    private static String pair(String a, String b) {
        return a.compareTo(b) <= 0 ? a + "|" + b : b + "|" + a;
    }

    public Faction faction(String id) {
        return require(factions, id, "势力");
    }

    /** 空白城的归属为空串。 */
    public static boolean blank(String factionId) {
        return factionId == null || factionId.isEmpty();
    }

    public String factionName(String factionId) {
        return blank(factionId) ? "空白" : faction(factionId).name();
    }

    public int factionColor(String factionId) {
        return blank(factionId) ? 0x8A8F86 : faction(factionId).colorRgb();
    }

    public boolean playerOwns(String factionId) {
        return !blank(factionId) && faction(factionId).isPlayer();
    }

    public City city(String id) {
        return require(cities, id, "城池");
    }

    public Officer officer(String id) {
        return require(officers, id, "武将");
    }

    private static <T> T require(Map<String, T> m, String id, String kind) {
        T v = m.get(id);
        if (v == null) {
            throw new IllegalArgumentException(kind + "不存在: " + id);
        }
        return v;
    }

    public Optional<City> cityAt(Hex hex) {
        return cities.values().stream().filter(c -> c.hex().equals(hex)).findFirst();
    }

    public List<City> citiesOf(String factionId) {
        return cities.values().stream().filter(c -> c.factionId().equals(factionId)).toList();
    }

    /** 驻在某城的武将（不含被俘者）。 */
    public List<Officer> officersIn(String cityId) {
        return officers.values().stream().filter(o -> cityId.equals(o.cityId())).toList();
    }

    public Optional<Officer> governorOf(City city) {
        return city.governorId() == null ? Optional.empty() : Optional.of(officer(city.governorId()));
    }

    /** 治理分：有太守取其治理岗位分，空缺按代理 40 计。 */
    public double governanceScore(City city) {
        return governorOf(city).map(g -> Job.GOVERN.score(g.stats())).orElse(CityEconomy.ACTING_GOVERNANCE);
    }

    /** 无战事、通商正常时的旬末收支预览。 */
    public CityTurnPreview previewTurn(City city) {
        return CityEconomy.preview(
            city, governanceScore(city), officersIn(city.id()).size(), season, 1.0);
    }
}
