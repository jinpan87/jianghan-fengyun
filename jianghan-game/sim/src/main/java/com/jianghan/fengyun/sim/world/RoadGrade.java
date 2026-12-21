package com.jianghan.fengyun.sim.world;

/** 道路等级。入格点数见设计书 24.4。 */
public enum RoadGrade {
    NONE("", 0),
    HIGHWAY("大路", 1),
    TRAIL("小路", 2),
    MOUNTAIN("山路", 3);

    private final String label;
    private final int enterCost;

    RoadGrade(String label, int enterCost) {
        this.label = label;
        this.enterCost = enterCost;
    }

    public String label() {
        return label;
    }

    /** 平地行军入格点数。没有路时为 0。 */
    public int enterCost() {
        return enterCost;
    }

    boolean fasterThan(RoadGrade other) {
        return enterCost > 0 && (other.enterCost == 0 || enterCost < other.enterCost);
    }
}
