package com.jianghan.fengyun.sim.officer;

/** 武将当前岗位（设计书第 3 节、第 9 节 Posting）。 */
public enum OfficerRole {
    GOVERNOR("太守"),
    CIVIL("政务"),
    GENERAL("主将"),
    STRATEGIST("军师"),
    LIEUTENANT("裨将"),
    RETINUE("随行"),
    IDLE("待命");

    private final String label;

    OfficerRole(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 军中岗位必须挂在一支军队上。 */
    public boolean isArmyRole() {
        return this == GENERAL || this == STRATEGIST || this == LIEUTENANT || this == RETINUE;
    }
}
