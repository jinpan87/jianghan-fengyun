package com.jianghan.fengyun.sim.army;

/** 兵种：基础四兵种加附属攻城兵（设计书 4A.1）。 */
public enum TroopType {
    CAVALRY("骑兵"),
    INFANTRY("步兵"),
    SPEAR("枪兵"),
    ARCHER("弓兵"),
    SIEGE("攻城兵");

    private final String label;

    TroopType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 骑步枪弓为可编入阵位的基础兵种，参与适性与克制。 */
    public boolean isBasicArm() {
        return this != SIEGE;
    }
}
