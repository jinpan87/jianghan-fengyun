package com.jianghan.fengyun.sim.officer;

/** 兵种适性 S/A/B/C，对应攻防修正 +0.10 / 0 / −0.08 / −0.16（设计书 6.1）。 */
public enum Aptitude {
    S(0.10),
    A(0.0),
    B(-0.08),
    C(-0.16);

    private final double modifier;

    Aptitude(double modifier) {
        this.modifier = modifier;
    }

    public double modifier() {
        return modifier;
    }
}
