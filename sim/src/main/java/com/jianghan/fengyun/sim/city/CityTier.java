package com.jianghan.fengyun.sim.city;

/** 城市规模与各项上限（设计书 4.1 与 4A.3）。 */
public enum CityTier {
    SMALL("小城", 80_000, 70, 600, 12_000),
    PREFECTURE("郡城", 160_000, 85, 1_000, 24_000),
    PROVINCE("州城", 300_000, 100, 1_500, 40_000);

    private final String label;
    private final int populationCap;
    private final int developmentCap;
    private final int wallCap;
    private final int garrisonCap;

    CityTier(String label, int populationCap, int developmentCap, int wallCap, int garrisonCap) {
        this.label = label;
        this.populationCap = populationCap;
        this.developmentCap = developmentCap;
        this.wallCap = wallCap;
        this.garrisonCap = garrisonCap;
    }

    public String label() {
        return label;
    }

    public int populationCap() {
        return populationCap;
    }

    /** 农业与商业共用的开发上限。 */
    public int developmentCap() {
        return developmentCap;
    }

    public int wallCap() {
        return wallCap;
    }

    /** 驻军容量：只限制各兵种可战兵与伤兵的总和。 */
    public int garrisonCap() {
        return garrisonCap;
    }
}
