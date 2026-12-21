package com.jianghan.fengyun.sim.officer;

/**
 * 有效岗位分（设计书第 3 节）：由五维按固定权重折算，结果仍在 1–100。
 * 权重依次为 统、武、智、政、魅。
 */
public enum Job {
    AGRICULTURE("农业", 0, 0, 0.20, 0.80, 0),
    COMMERCE("商业", 0, 0, 0, 0.70, 0.30),
    PACIFY("安民", 0, 0, 0, 0.40, 0.60),
    RECRUIT("征兵", 0.30, 0.20, 0, 0, 0.50),
    DRILL("训练", 0.60, 0.40, 0, 0, 0),
    WALL_REPAIR("修城", 0, 0, 0.30, 0.70, 0),
    SCOUT("侦察", 0.20, 0, 0.80, 0, 0),
    GOVERN("治理", 0, 0, 0, 0.70, 0.30);

    private final String label;
    private final double wLead;
    private final double wWar;
    private final double wIntel;
    private final double wPol;
    private final double wCha;

    Job(String label, double wLead, double wWar, double wIntel, double wPol, double wCha) {
        this.label = label;
        this.wLead = wLead;
        this.wWar = wWar;
        this.wIntel = wIntel;
        this.wPol = wPol;
        this.wCha = wCha;
    }

    public String label() {
        return label;
    }

    public double score(Stats5 s) {
        return wLead * s.lead() + wWar * s.war() + wIntel * s.intel() + wPol * s.pol() + wCha * s.cha();
    }
}
