package com.jianghan.fengyun.sim.city;

import com.jianghan.fengyun.sim.world.Hex;
import java.util.Objects;

/**
 * 城市状态（设计书第 4 节）：居民人口、农业、商业、民心、金、粮、城墙、训练、士气、兵种池。
 * 居民不含现役和伤兵；新兵从居民转入守军，出征从守军转入部队。
 */
public final class City {

    private final String id;
    private final String name;
    private final Hex hex;
    private final CityTier tier;
    private String province = "";

    private String factionId;
    private String governorId;

    private int population;
    private int agriculture;
    private int commerce;
    private int loyalty;
    private int gold;
    private int food;
    private int wall;
    private int training;
    private int morale;
    private TroopPool pool = new TroopPool();
    private Engines engines = Engines.NONE;
    private final java.util.Map<Facility, String> supervisors = new java.util.EnumMap<>(Facility.class);
    private boolean recruiting;

    public City(String id, String name, Hex hex, String factionId, CityTier tier) {
        this.id = Objects.requireNonNull(id, "id");
        this.name = Objects.requireNonNull(name, "name");
        this.hex = Objects.requireNonNull(hex, "hex");
        this.factionId = factionId == null ? "" : factionId;
        this.tier = Objects.requireNonNull(tier, "tier");
    }

    /**
     * 首轮平衡基准的郡城（设计书 4.1）：P=100,000，A=70，B=60，H=80，金=3,000，粮=6,000，
     * 训练=士气=70，城墙=1,000。
     */
    public static City baselinePrefecture(String id, String name, Hex hex, String factionId) {
        return baseline(id, name, hex, factionId, CityTier.PREFECTURE);
    }

    /** 使用同一套基准起始数值、指定规模的城市（上限随规模变化，起始值不变）。 */
    public static City baseline(String id, String name, Hex hex, String factionId, CityTier tier) {
        City c = new City(id, name, hex, factionId, tier);
        c.population = 100_000;
        c.agriculture = 70;
        c.commerce = 60;
        c.loyalty = 80;
        c.gold = 3_000;
        c.food = 6_000;
        c.wall = 1_000;
        c.training = 70;
        c.morale = 70;
        return c;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public Hex hex() {
        return hex;
    }

    public CityTier tier() {
        return tier;
    }

    /** 所属州，例如「荆州」。未标注时为空串。 */
    public String province() {
        return province;
    }

    public void setProvince(String province) {
        this.province = province == null ? "" : province;
    }

    public String factionId() {
        return factionId;
    }

    public void setFactionId(String factionId) {
        this.factionId = factionId == null ? "" : factionId;
    }

    /** 太守武将 id，空缺为 null。 */
    public String governorId() {
        return governorId;
    }

    public void setGovernorId(String governorId) {
        this.governorId = governorId;
    }

    public int population() {
        return population;
    }

    public int agriculture() {
        return agriculture;
    }

    public int commerce() {
        return commerce;
    }

    /** 民心 0–100。 */
    public int loyalty() {
        return loyalty;
    }

    public int gold() {
        return gold;
    }

    public int food() {
        return food;
    }

    public int wall() {
        return wall;
    }

    public int wallMax() {
        return tier.wallCap();
    }

    public int training() {
        return training;
    }

    public int morale() {
        return morale;
    }

    public TroopPool pool() {
        return pool;
    }

    public Engines engines() {
        return engines;
    }

    public City setPopulation(int v) {
        this.population = v;
        return this;
    }

    public City setAgriculture(int v) {
        this.agriculture = v;
        return this;
    }

    public City setCommerce(int v) {
        this.commerce = v;
        return this;
    }

    public City setLoyalty(int v) {
        this.loyalty = v;
        return this;
    }

    public City setGold(int v) {
        this.gold = v;
        return this;
    }

    public City setFood(int v) {
        this.food = v;
        return this;
    }

    public City setWall(int v) {
        this.wall = v;
        return this;
    }

    public City setTraining(int v) {
        this.training = v;
        return this;
    }

    public City setMorale(int v) {
        this.morale = v;
        return this;
    }

    public City setPool(TroopPool pool) {
        this.pool = Objects.requireNonNull(pool, "pool");
        return this;
    }

    public City setEngines(Engines engines) {
        this.engines = Objects.requireNonNull(engines, "engines");
        return this;
    }

    /** 设施监管武将 id（可能已失效，以 Supervision.supervisor 为准）。 */
    public String supervisorId(Facility f) {
        return supervisors.get(f);
    }

    public void setSupervisor(Facility f, String officerId) {
        if (officerId == null) {
            supervisors.remove(f);
        } else {
            supervisors.put(f, officerId);
        }
    }

    /** 常设征兵：开启后每旬自动征集，驻军满即停。 */
    public boolean recruiting() {
        return recruiting;
    }

    public City setRecruiting(boolean on) {
        this.recruiting = on;
        return this;
    }

    /** 驻军容量上限。 */
    public int garrisonCap() {
        return tier.garrisonCap();
    }

    /** 检查所有数值落在合法区间内，不合法时抛出说明具体字段的异常。 */
    public void validate() {
        require(population >= 0 && population <= tier.populationCap(), "人口", population, tier.populationCap());
        require(agriculture >= 0 && agriculture <= tier.developmentCap(), "农业", agriculture, tier.developmentCap());
        require(commerce >= 0 && commerce <= tier.developmentCap(), "商业", commerce, tier.developmentCap());
        require(loyalty >= 0 && loyalty <= 100, "民心", loyalty, 100);
        require(gold >= 0, "金", gold, Integer.MAX_VALUE);
        require(food >= 0, "粮", food, Integer.MAX_VALUE);
        require(wall >= 0 && wall <= tier.wallCap(), "城墙", wall, tier.wallCap());
        require(training >= 0 && training <= 100, "训练", training, 100);
        require(morale >= 0 && morale <= 100, "士气", morale, 100);
        require(pool.total() <= tier.garrisonCap(), "驻军", pool.total(), tier.garrisonCap());
    }

    private void require(boolean ok, String field, int value, int max) {
        if (!ok) {
            throw new IllegalStateException(name + " 的" + field + "不合法: " + value + "（上限 " + max + "）");
        }
    }
}
