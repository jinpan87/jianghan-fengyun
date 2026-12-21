package com.jianghan.fengyun.sim.army;

/** 野外军队状态。 */
public enum ArmyStatus {
    FIELD("行军"),
    CAMP("扎营"),
    RETREATING("撤退"),
    DISBANDED("解散");

    private final String label;

    ArmyStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}