package com.jianghan.fengyun.sim.city;

/** 器械库存，按架计（设计书 4B.3）：冲车、井阑、投石。 */
public record Engines(int ram, int tower, int catapult) {

    public static final Engines NONE = new Engines(0, 0, 0);

    public Engines {
        if (ram < 0 || tower < 0 || catapult < 0) {
            throw new IllegalArgumentException("器械数量不能为负");
        }
    }

    public int total() {
        return ram + tower + catapult;
    }
}
